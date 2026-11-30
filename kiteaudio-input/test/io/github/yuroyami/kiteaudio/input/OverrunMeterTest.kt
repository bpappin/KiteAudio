package io.github.yuroyami.kiteaudio.input

import io.github.yuroyami.kiteaudio.input.internal.OverrunMeter
import kotlin.test.Test
import kotlin.test.assertEquals

/** Checks the estimate of the samples that a platform drops while the capture callback keeps its thread. */
class OverrunMeterTest {
    private var now = 0L
    private val meter = OverrunMeter(bufferSamples = 3840) { now }

    private fun advanceMillis(millis: Long) {
        now += millis * 1_000_000
    }

    @Test
    fun theFirstReadDropsNothing() {
        advanceMillis(500)
        assertEquals(0, meter.droppedBeforeRead())
    }

    @Test
    fun aFastCallbackDropsNothing() {
        meter.readReturned()
        advanceMillis(10)
        assertEquals(0, meter.droppedBeforeRead())
    }

    @Test
    fun aCallbackAsLongAsTheBufferDropsNothing() {
        meter.readReturned()
        advanceMillis(80)
        assertEquals(0, meter.droppedBeforeRead())
    }

    @Test
    fun aSlowCallbackDropsTheSamplesBeyondTheBuffer() {
        meter.readReturned()
        // 100 ms are 4800 samples at 48 kHz, and the buffer holds 3840 of them.
        advanceMillis(100)
        assertEquals(960, meter.droppedBeforeRead())
    }
}
