# kiteaudio-input

> [!WARNING]
> This module is experimental. Every declaration needs `@OptIn(ExperimentalKiteAudioApi::class)`, and the API
> can change in any release.

`kiteaudio-input` is the microphone module of [KiteAudio](../README.md). It records the default microphone
as mono Float32 samples at 48 kHz, and it calls your code with frames of one fixed size (20 ms by default).
It uses Java Sound on the JVM, `AudioRecord` on Android and `AVAudioEngine` on iOS. With
`AudioInputSource.Voice` it asks the platform for its echo canceller and its noise suppressor. Your app asks
for the microphone permission before it opens the input, and on iOS your app sets the audio session category.
