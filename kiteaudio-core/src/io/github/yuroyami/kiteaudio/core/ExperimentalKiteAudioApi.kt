package io.github.yuroyami.kiteaudio.core

/**
 * Marks a KiteAudio API that is experimental. It can change or disappear in any release.
 *
 * To use such an API, add `@OptIn(ExperimentalKiteAudioApi::class)` to the code that calls it.
 */
@RequiresOptIn(level = RequiresOptIn.Level.ERROR, message = "This KiteAudio API is experimental and can change in any release.")
@Retention(AnnotationRetention.BINARY)
public annotation class ExperimentalKiteAudioApi
