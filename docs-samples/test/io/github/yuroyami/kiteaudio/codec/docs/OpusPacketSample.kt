package io.github.yuroyami.kiteaudio.codec.docs

// --8<-- [start:imports]
import io.github.yuroyami.kiteaudio.codec.OpusPacketDecoder
import io.github.yuroyami.kiteaudio.codec.OpusPacketEncoder
import io.github.yuroyami.kiteaudio.core.ExperimentalKiteAudioApi
// --8<-- [end:imports]
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// --8<-- [start:sender]
/** Encodes 20 ms frames of mono sound at 48 kHz, one Opus packet for each frame. */
@OptIn(ExperimentalKiteAudioApi::class)
class PacketSender(private val send: (ByteArray, Int) -> Unit) {
    private val encoder = OpusPacketEncoder(channels = 1, bitrate = 32_000, frameSamples = 960)
    private val packet = ByteArray(OpusPacketEncoder.MAX_PACKET_BYTES)  // reused for every packet

    /** [frame] holds 960 samples in the range -1 to 1. */
    fun onFrame(frame: FloatArray) {
        val length = encoder.encode(frame, 0, packet)
        send(packet, length)  // the receiver of the bytes copies them before the next frame
    }
}
// --8<-- [end:sender]

// --8<-- [start:receiver]
/** Decodes the packets of one stream into 20 ms frames, and fills the place of each lost packet. */
@OptIn(ExperimentalKiteAudioApi::class)
class PacketReceiver {
    private val decoder = OpusPacketDecoder(sampleRate = 48_000, channels = 1)

    /** The decoded frame. It is reused for the next packet. */
    val pcm = FloatArray(960)

    /** Decodes the packet that arrived, or hides a lost one when [packet] is null. Returns the samples in [pcm]. */
    fun next(packet: ByteArray?, length: Int): Int =
        if (packet != null) decoder.decode(packet, 0, length, pcm) else decoder.conceal(960, pcm)
}
// --8<-- [end:receiver]

@OptIn(ExperimentalKiteAudioApi::class)
class OpusPacketSampleTest {

    @Test
    fun framesGoThroughPacketsAndALostPacketIsHidden() {
        val frames = 25
        val tone = FloatArray(frames * 960) { 0.4f * sin(2 * PI * 440.0 * it / 48_000).toFloat() }
        val packets = ArrayList<ByteArray>()
        val sender = PacketSender { bytes, length -> packets += bytes.copyOf(length) }
        val frame = FloatArray(960)
        for (i in 0 until frames) {
            tone.copyInto(frame, 0, i * 960, (i + 1) * 960)
            sender.onFrame(frame)
        }
        assertEquals(frames, packets.size)
        assertTrue(packets.all { it.size in 2..OpusPacketEncoder.MAX_PACKET_BYTES })
        // 32 kbit/s is 80 bytes for each 20 ms. The size follows the sound, so compare the average loosely.
        val average = packets.sumOf { it.size } / frames
        assertTrue(average in 40..160, "the average packet has $average bytes")

        val receiver = PacketReceiver()
        var peak = 0f
        for ((index, packet) in packets.withIndex()) {
            // The packet at index 10 is lost on the way.
            val lost = index == 10
            assertEquals(960, receiver.next(if (lost) null else packet, packet.size), "packet $index")
            assertTrue(receiver.pcm.all { it.isFinite() }, "packet $index")
            if (!lost && index > 2) for (sample in receiver.pcm) peak = maxOf(peak, abs(sample))
        }
        // The tone has a peak of 0.4, and a lossy coding changes it a little.
        assertTrue(peak in 0.2f..0.6f, "the decoded peak is $peak")
    }
}
