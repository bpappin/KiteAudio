package io.github.yuroyami.kiteaudio.input.internal

/** The sample rate of every input, in samples per second. */
internal const val SAMPLE_RATE: Int = 48_000

/**
 * Works out the samples that a platform dropped while the capture callback kept the capture thread.
 *
 * A platform keeps at most [bufferSamples] samples while nothing reads them. Sound that arrives after the
 * buffer is full is lost, and the platforms do not count it. The time between two reads tells how much
 * sound arrived, so the part beyond the buffer is lost at least. The buffer can hold older sound when the
 * wait starts, so the true loss can be higher.
 */
internal class OverrunMeter(private val bufferSamples: Int, private val nowNanos: () -> Long) {
    private var returnedAt = 0L
    private var hasRead = false

    /** Call when a blocking read returns. */
    fun readReturned() {
        returnedAt = nowNanos()
        hasRead = true
    }

    /** Call before the next blocking read. Returns the samples that were lost since the last read, or 0. */
    fun droppedBeforeRead(): Int {
        if (!hasRead) return 0
        val arrived = (nowNanos() - returnedAt) * SAMPLE_RATE / 1_000_000_000
        return (arrived - bufferSamples).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    }
}
