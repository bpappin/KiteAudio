package io.github.yuroyami.kiteaudio.codec.docs

// --8<-- [start:imports]
import io.github.yuroyami.kiteaudio.codec.AudioKodec
import io.github.yuroyami.kiteaudio.codec.EncodeTarget
import io.github.yuroyami.kiteaudio.core.AudioFormat
import io.github.yuroyami.kiteaudio.core.ExperimentalKiteAudioApi
import io.github.yuroyami.kiteaudio.input.AudioInputEvent
import io.github.yuroyami.kiteaudio.input.AudioInputSource
import io.github.yuroyami.kiteaudio.input.openAudioInput
import java.util.concurrent.CountDownLatch
// --8<-- [end:imports]
import io.github.yuroyami.kiteaudio.input.audioInputAvailable
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

// --8<-- [start:record]
/** Records [millis] milliseconds from the default microphone and returns them as a 16-bit WAV file. */
@OptIn(ExperimentalKiteAudioApi::class)
fun recordWav(millis: Int): ByteArray {
    val recorded = FloatArray(48 * millis)  // the input always records 48 kHz mono
    var filled = 0  // only the capture callback writes it
    val ended = CountDownLatch(1)

    val input = openAudioInput(frameSamples = 960, source = AudioInputSource.Raw) { event ->
        // Stopped ends every stream. A start that fails sends Failed and no Stopped.
        if (event is AudioInputEvent.Stopped || event is AudioInputEvent.Failed) ended.countDown()
    }
    try {
        input.start { pcm, frames ->
            // pcm is reused for the next frame, so copy the samples out.
            val count = minOf(frames, recorded.size - filled)
            pcm.copyInto(recorded, filled, 0, count)
            filled += count
            if (filled == recorded.size) input.stop()
        }
        ended.await()
    } finally {
        input.close()
    }
    return AudioKodec.encode(recorded.copyOf(filled), AudioFormat(48_000, 1), EncodeTarget.wav(16))
}
// --8<-- [end:record]

@OptIn(ExperimentalKiteAudioApi::class)
class InputSampleTest {

    @Test(timeout = 20_000)
    fun recordAWavFile() {
        assumeTrue("this machine has no microphone", audioInputAvailable())
        val wav = AudioKodec.decode(recordWav(250))
        assertEquals(48_000, wav.format.sampleRate)
        assertEquals(1, wav.format.channels)
    }

    @Test
    fun anUnsupportedFrameSizeIsRefusedBeforeTheMicrophoneOpens() {
        assertFailsWith<IllegalArgumentException> { openAudioInput(frameSamples = 100) }
    }
}
