package io.github.yuroyami.kiteaudio.consumer

import io.github.yuroyami.kiteaudio.core.ExperimentalKiteAudioApi
import io.github.yuroyami.kiteaudio.input.AudioCaptureCallback
import io.github.yuroyami.kiteaudio.input.AudioInputEvent
import io.github.yuroyami.kiteaudio.input.AudioInputSource
import io.github.yuroyami.kiteaudio.input.VoiceProcessing
import io.github.yuroyami.kiteaudio.input.audioInputAvailable
import io.github.yuroyami.kiteaudio.input.openAudioInput
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@OptIn(ExperimentalKiteAudioApi::class)
class InputConsumerTest {

    @Test
    fun theInputTypesLinkWithoutAMicrophone() {
        // A runner has no microphone, so the test opens none. It only asks whether one exists.
        audioInputAvailable()
        assertEquals(listOf(AudioInputSource.Voice, AudioInputSource.Raw), AudioInputSource.entries)

        val off = VoiceProcessing(echoCanceller = false, noiseSuppressor = false, gainControl = false)
        val event: AudioInputEvent = AudioInputEvent.Started(off)
        assertEquals(off, (event as AudioInputEvent.Started).processing)

        var total = 0f
        val sum = AudioCaptureCallback { pcm, frames -> for (i in 0 until frames) total += pcm[i] }
        sum.captured(floatArrayOf(0.25f, 0.25f, 1f), 2)
        assertEquals(0.5f, total)
    }

    @Test
    fun aFrameSizeThatIsNotSupportedIsRefused() {
        assertFailsWith<IllegalArgumentException> { openAudioInput(frameSamples = 100) }
    }
}
