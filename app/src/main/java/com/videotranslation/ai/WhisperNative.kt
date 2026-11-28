package com.videotranslation.ai

/**
 * JNI facade for the local whisper.cpp engine.
 * Audio must be mono PCM float at 16 kHz.
 */
internal object WhisperNative {
    init { System.loadLibrary("vta_whisper") }
    external fun loadModel(modelPath: String): Boolean
    external fun transcribe(samples16kMono: FloatArray, language: String, translateToEnglish: Boolean): String
    external fun unload()
}
