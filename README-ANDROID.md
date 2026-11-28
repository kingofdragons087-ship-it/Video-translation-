# Video Translation AI — Android (Kotlin)

Native Android application built with Kotlin and Jetpack Compose. This client uploads selected media to the Whisper FastAPI service and saves the returned English SRT file through Android's document picker.

## Build
Use Android Studio with JDK 17 and Android SDK 35. Open the repository and run the app module.

A GitHub Actions workflow is included to build a debug APK.

## Backend
The app expects a reachable Whisper server URL, configured from the Settings gear. The default is Android Emulator's host alias `http://10.0.2.2:8000`. For a physical phone, enter the server's reachable LAN/public URL. The existing Python Whisper API is still the processing backend; this Android app replaces the web interface, not the AI engine.

## Supported media
Video and audio formats supported by the server's FFmpeg/Whisper installation. The app focuses on English output in this first build.
