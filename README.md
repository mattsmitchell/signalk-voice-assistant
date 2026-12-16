# Boaty Whisper 0.3.2

Standalone Android ARM64 experiment. Install alongside Boaty Trial or PUT and stop the other listener. The package org.signalk.voice.puttest.whisper has independent preferences and Android Keystore access. Keep the working app installed. A new debug runner may sign future builds differently.

## Compare engines

Grant microphone access. Leave live commands unchecked. Select Whisper base.en and tap Listen / save. Say “Hey Bosun, what is the water depth?” in one breath. The screen shows the transcript, decode time and a local preview. Stop before selecting tiny.en or Vosk. Wake phrases are comma-separated exact prefixes. A wake alone opens a six-second follow-up. Talk once bypasses wake matching.

Whisper runs locally on four threads. An energy threshold splits speech with up to 500 ms pre-roll and 700 ms silence. The displayed time excludes endpoint detection. Clips over 15 seconds including padding are discarded. Continuous music can prevent a quiet boundary. If decoding is still busy at the next boundary the new clip is dropped. Transcripts can include unrelated conversations and are displayed in memory. No microphone audio is uploaded. Preview does no Signal K interpretation.

## Short audio context experiment

Short context is enabled by default. Whisper limits the encoder context to the clip duration plus a margin, with a minimum of 256 positions. Uncheck it and tap Listen / save to compare with the original full context. Recognition accuracy and speed on the tablet still need measurement. The displayed milliseconds include worker scheduling and transcription after the speech boundary, excluding the 700 ms silence detector and the time spent speaking. Tiny English is also available in the engine selector.

## Live test

Use a trusted LAN. HTTP exposes tokens and commands in transit. Tap Request / Check, approve the displayed Boaty Android ID for read/write in Signal K, tap Request / Check again, then Probe. Check live commands and tap Listen / save. Start with a battery query. The Signal K plugin controls permissions. Stop before changing settings. Probe and pairing contact the server independently of preview. Never repeat a timed-out equipment command without checking its result.

## Build

See .github/workflows/android.yml for Android SDK 35, JDK 17, Gradle 8.9 and model preparation. Start in a fresh checkout. The build includes Vosk small US English 0.15 and whisper.cpp v1.7.6 with the English base and tiny models. Use a consistent private signing key for repeatable upgrades. Never commit signing secrets.

## Recording samples

Enable Record WAV + JSON and Listen / save. Stop before exporting a ZIP or clearing samples. Files may contain private conversations. Up to 100 samples are retained in app-private storage. Vosk timings sum recognition calls across the utterance; Whisper timings measure processing after speech segmentation. The JSON expectedText field can be filled in manually for regression tests. Vosk clips longer than 15 seconds are skipped. Export uses Android's document picker.
