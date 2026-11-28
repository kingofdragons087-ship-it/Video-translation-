# Video Translation AI — Offline Android

Native Android app that uses **whisper.cpp locally on the device**. No API server, account, subscription, or cloud processing.

## Workflow
1. Download the Tiny Whisper model once (roughly 75 MB; network required for this step).
2. Pick a supported video or audio file using Android's file picker.
3. Decode its audio track with Android MediaCodec, mix down to mono and resample to 16 kHz.
4. Run local Whisper translation and save timed English captions as an SRT file.

## Requirements
- Android 7.0+ (API 24)
- ARM64 or ARMv7 CPU
- Model download needs internet; after the model is installed, the app is designed to work offline.
- Whisper Tiny can be slow on older phones and memory use can be significant. A 2 GB RAM device may struggle with long media.

## Build
GitHub Actions fetches whisper.cpp source and runs Gradle/CMake to produce a debug APK. Build environment: JDK 17, Android SDK, NDK 27.2, CMake 3.22.1.

## Limitations / test status
- Android MediaCodec can decode common media codecs supported by the phone; unsupported files will fail.
- The current JNI integration and full device performance still need a successful CI build and device testing.
- Translation mode outputs English. It is not an Arabic-to-other-language translator.
