package io.github.yuroyami.kiteaudio.input

import io.github.yuroyami.kiteaudio.core.ExperimentalKiteAudioApi

@ExperimentalKiteAudioApi
@Throws(Exception::class)
public actual fun openAudioInput(
    frameSamples: Int,
    source: AudioInputSource,
    onEvent: (AudioInputEvent) -> Unit,
): AudioInput = throw UnsupportedOperationException("kiteaudio-input has no microphone on this platform yet")

@ExperimentalKiteAudioApi
public actual fun audioInputAvailable(): Boolean = false
