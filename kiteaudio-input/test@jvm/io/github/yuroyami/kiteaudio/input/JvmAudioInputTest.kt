package io.github.yuroyami.kiteaudio.input

import io.github.yuroyami.kiteaudio.core.ExperimentalKiteAudioApi
import java.lang.reflect.Proxy
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.sound.sampled.TargetDataLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue

/**
 * Checks the Java Sound microphone. The tests with "aLine" in the name need a real input line and are
 * skipped on a machine with none. The other tests use a fake line.
 */
@OptIn(ExperimentalKiteAudioApi::class)
class JvmAudioInputTest {

    /**
     * A line that delivers silence in real time, 20 ms for each read of 960 samples.
     * After [fullReads] reads it returns no bytes, as a line does that the system stopped.
     */
    private class FakeLine(private val fullReads: Int = Int.MAX_VALUE) {
        @Volatile private var running = false
        private val reads = AtomicInteger()

        val line: TargetDataLine = Proxy.newProxyInstance(
            TargetDataLine::class.java.classLoader, arrayOf(TargetDataLine::class.java),
        ) { proxy, method, arguments ->
            when (method.name) {
                "start" -> { running = true; null }
                "stop", "close" -> { running = false; null }
                "flush" -> null
                "isOpen" -> true
                "getBufferSize" -> 4 * 960 * 2
                "read" -> if (reads.incrementAndGet() > fullReads) 0 else {
                    var waited = 0
                    while (running && waited++ < 20) Thread.sleep(1)
                    if (running) arguments[2] as Int else 0
                }
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === arguments[0]
                "toString" -> "FakeLine"
                else -> throw UnsupportedOperationException(method.name)
            }
        } as TargetDataLine
    }

    private class Events {
        val list = CopyOnWriteArrayList<AudioInputEvent>()
        val stopped = CountDownLatch(1)
        val observer: (AudioInputEvent) -> Unit = {
            list += it
            if (it is AudioInputEvent.Stopped) stopped.countDown()
        }
    }

    @Test
    fun availabilityNeverThrows() {
        val available: Boolean = audioInputAvailable()
        println("a microphone line is available: $available")
    }

    @Test
    fun withoutALineTheOpenFailsClearly() {
        assumeTrue(!audioInputAvailable(), "this machine has a microphone line")
        assertFailsWith<UnsupportedOperationException> { openAudioInput() }
    }

    @Test
    fun aLineDeliversExactFrames() {
        assumeTrue(audioInputAvailable(), "this machine has no microphone line")
        val events = Events()
        val sizes = CopyOnWriteArrayList<Int>()
        val ten = CountDownLatch(10)
        val input = openAudioInput(onEvent = events.observer)
        try {
            assertEquals(960, input.frameSamples)
            input.start { _, frames ->
                sizes += frames
                ten.countDown()
            }
            assertTrue(ten.await(2, TimeUnit.SECONDS), "10 frames in 2 s, got ${sizes.size} with the events ${events.list}")
            assertTrue(input.isRunning)
            assertTrue(sizes.all { it == 960 }, "every frame has 960 samples: $sizes")
        } finally {
            input.stop()
            input.close()
        }
        assertFalse(input.isRunning)
        assertTrue(events.stopped.await(2, TimeUnit.SECONDS), "Stopped arrives: ${events.list}")
        assertEquals(AudioInputEvent.Started(VoiceProcessing(false, false, false)), events.list.first())
        assertEquals(AudioInputEvent.Stopped, events.list.last())
    }

    @Test
    fun aBadFrameSizeIsRefusedBeforeTheLineOpens() {
        assertFailsWith<IllegalArgumentException> { openAudioInput(frameSamples = 1000) }
    }

    @Test
    fun stopIsSafeTwice() {
        val events = Events()
        val input = JvmAudioInput(960, FakeLine().line, events.observer)
        val first = CountDownLatch(1)
        input.start { _, _ -> first.countDown() }
        assertTrue(first.await(2, TimeUnit.SECONDS), "a frame arrives")
        input.stop()
        input.stop()
        assertFalse(input.isRunning)
        input.close()
        input.close()
        assertEquals(1, events.list.count { it is AudioInputEvent.Stopped })
    }

    @Test
    fun anInputRecordsAgainAfterAStop() {
        val events = Events()
        val input = JvmAudioInput(960, FakeLine().line, events.observer)
        for (round in 1..2) {
            val first = CountDownLatch(1)
            input.start { _, _ -> first.countDown() }
            assertTrue(first.await(2, TimeUnit.SECONDS), "a frame arrives in round $round")
            input.stop()
        }
        input.close()
        assertEquals(2, events.list.count { it is AudioInputEvent.Started })
        assertEquals(2, events.list.count { it is AudioInputEvent.Stopped })
    }

    @Test
    fun framesKeepTheirSizeForEveryFrameSize() {
        for (frameSamples in intArrayOf(120, 240, 480, 960)) {
            val sizes = CopyOnWriteArrayList<Int>()
            val enough = CountDownLatch(8)
            val input = JvmAudioInput(frameSamples, FakeLine().line) {}
            input.start { _, frames ->
                sizes += frames
                enough.countDown()
            }
            assertTrue(enough.await(2, TimeUnit.SECONDS), "8 frames of $frameSamples samples")
            input.close()
            assertTrue(sizes.all { it == frameSamples }, "$frameSamples: $sizes")
        }
    }

    @Test
    fun aLineThatStopsDeliveringIsReportedLost() {
        val events = Events()
        val input = JvmAudioInput(960, FakeLine(fullReads = 3).line, events.observer)
        input.start { _, _ -> }
        assertTrue(events.stopped.await(2, TimeUnit.SECONDS), "Stopped arrives: ${events.list}")
        assertFalse(input.isRunning)
        assertIs<AudioInputEvent.DeviceLost>(events.list[events.list.size - 2])
        assertEquals(AudioInputEvent.Stopped, events.list.last())
        input.close()
    }

    @Test
    fun aCallbackThatThrowsIsReportedAndEndsTheStream() {
        val events = Events()
        val input = JvmAudioInput(960, FakeLine().line, events.observer)
        input.start { _, _ -> throw IllegalStateException("the callback broke") }
        assertTrue(events.stopped.await(2, TimeUnit.SECONDS), "Stopped arrives: ${events.list}")
        assertFalse(input.isRunning)
        val failed = assertIs<AudioInputEvent.Failed>(events.list[events.list.size - 2])
        assertIs<IllegalStateException>(failed.cause)
        input.close()
    }

    @Test
    fun aCallbackSlowerThanTheLineBufferIsReportedAsAnOverrun() {
        val events = Events()
        val calls = AtomicInteger()
        val second = CountDownLatch(2)
        val input = JvmAudioInput(960, FakeLine().line, events.observer)
        // The fake line holds 80 ms. The first callback keeps the thread for 150 ms.
        input.start { _, _ ->
            if (calls.getAndIncrement() == 0) Thread.sleep(150)
            second.countDown()
        }
        assertTrue(second.await(2, TimeUnit.SECONDS), "a second frame arrives")
        input.close()
        val overrun = events.list.filterIsInstance<AudioInputEvent.Overrun>().firstOrNull()
        assertTrue(overrun != null && overrun.droppedFrames >= 3000, "70 ms or more were lost: ${events.list}")
    }

    @Test
    fun aStartAfterACloseIsRefused() {
        val input = JvmAudioInput(960, FakeLine().line) {}
        input.close()
        assertFailsWith<IllegalStateException> { input.start { _, _ -> } }
    }
}
