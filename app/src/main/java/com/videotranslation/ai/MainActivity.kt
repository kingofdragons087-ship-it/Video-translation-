package com.videotranslation.ai

import android.content.ContentResolver
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Download
import import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.URL
import java.util.Locale

private val Bg = Color(0xFF090D18)
private val Panel = Color(0xFF151E30)
private val Purple = Color(0xFF8C7BFF)
private val White = Color(0xFFF4F6FB)
private val Muted = Color(0xFF9AA8BF)
private const val MODEL_URL = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny.bin"
private const val MODEL_FILE = "ggml-tiny.bin"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { OfflineTranslationScreen(contentResolver, filesDir) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OfflineTranslationScreen(resolver: ContentResolver, filesDir: File) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val modelFile = remember { File(File(filesDir, "models"), MODEL_FILE) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf(0f) }
    var status by remember { mutableStateOf(if (modelFile.exists()) "Model downloaded. Ready to work offline." else "Download the AI model once to use offline.") }
    var srt by remember { mutableStateOf<String?>(null) }
    var outName by remember { mutableStateOf("subtitles.en.srt") }
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedUri = uri
            selectedName = displayName(resolver, uri) ?: "media"
            srt = null
            status = "File selected."
        }
    }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-subrip")) { uri ->
        if (uri != null && srt != null) scope.launch {
            withContext(Dispatchers.IO) { resolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(srt!!) } }
            status = "Subtitle file saved."
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Purple, background = Bg, surface = Panel)) {
        Box(Modifier.fillMaxSize().background(Bg)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.Center) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("VIDEO", color = Muted, fontSize = 11.sp, letterSpacing = 4.sp)
                        Text("TRANSLATION AI", color = White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("OFFLINE AI", color = Purple, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(28.dp))
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.Center) {
                        Icon(Icons.Default.Subtitles, null, tint = Purple, modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("Local Whisper Engine", color = White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text("Speech transcription & English translation", color = Muted, fontSize = 12.sp)
                        Spacer(Modifier.height(22.dp))
                        Button(onClick = {
                            downloading = true; downloadProgress = 0f; status = "Downloading model…"
                            scope.launch {
                                try {
                                    withContext(Dispatchers.IO) {
                                        modelFile.parentFile?.mkdirs()
                                        downloadModel(modelFile) { p -> downloadProgress = p }
                                    }
                                    status = "Model installed. You can now use the app offline."
                                } catch (e: Exception) {
                                    modelFile.delete()
                                    status = "Download failed: ${e.message ?: "network error"}"
                                } finally { downloading = false }
                            }
                        }, enabled = !downloading && !busy, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Default.Download, null); Spacer(Modifier.width(8.dp))
                            Text(if (modelFile.exists()) "Download / Replace model (Tiny)" else "Download AI model (Tiny)")
                        }
                        if (downloading) {
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth())
                            Text("${(downloadProgress * 100).toInt()}%", color = Muted, fontSize = 12.sp)
                        }
                        Text(if (modelFile.exists()) "Model ready • about 75 MB" else "First download requires internet • about 75 MB", color = Muted, fontSize = 12.sp)
                        Spacer(Modifier.height(22.dp))
                        OutlinedButton(onClick = { picker.launch(arrayOf("video/*", "audio/*")) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(8.dp))
                            Text(if (selectedName.isBlank()) "Choose video or audio" else "Select another file")
                        }
                        if (selectedName.isNotBlank()) {
                            Spacer(Modifier.height(8.dp)); Text(selectedName, color = White, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(18.dp))
                        Button(onClick = {
                            val uri = selectedUri ?: return@Button
                            if (busy || downloading || !modelFile.exists()) return@Button
                            busy = true; srt = null; status = "Decoding audio…"
                            scope.launch {
                                try {
                                    val result = withContext(Dispatchers.IO) {
                                        check(WhisperNative.loadModel(modelFile.absolutePath)) { "Whisper model failed to load" }
                                        val audio = decodeAudioTo16kMono(resolver, uri)
                                        status = "AI is transcribing / translating…"
                                        val json = WhisperNative.transcribe(audio, "auto", true)
                                        WhisperNative.unload()
                                        val subtitles = parseSegments(json)
                                        makeSrt(subtitles)
                                    }
                                    srt = result
                                    outName = selectedName.substringBeforeLast('.', selectedName).ifBlank { "subtitles" } + ".en.srt"
                                    status = "Finished. Save the SRT file."
                                } catch (e: Exception) {
                                    runCatching { WhisperNative.unload() }
                                    status = e.message ?: "Processing failed"
                                } finally { busy = false }
                            }
                        }, enabled = selectedUri != null && modelFile.exists() && !busy && !downloading, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp)) {
                            Text("Transcribe / Translate to English", fontWeight = FontWeight.Bold)
                        }
                        if (busy) { Spacer(Modifier.height(12.dp)); LinearProgressIndicator(Modifier.fillMaxWidth()) }
                        Spacer(Modifier.height(12.dp))
                        Text(status, color = if (srt != null) Color(0xFF70D9A7) else Muted, fontSize = 12.sp)
                        if (srt != null) {
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = { saver.launch(outName) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("Save .SRT") }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text("No server • No subscription • Local AI", color = Muted, fontSize = 12.sp)
                Text("Internet is only needed to download the model.", color = Muted, fontSize = 11.sp)
            }
        }
    }
}

private fun downloadModel(target: File, progress: (Float) -> Unit) {
    val temp = File(target.parentFile, target.name + ".download")
    val connection = URL(MODEL_URL).openConnection().apply { connectTimeout = 20000; readTimeout = 60000 }
    connection.connect()
    val total = connection.contentLengthLong
    connection.getInputStream().use { input ->
        temp.outputStream().buffered().use { output ->
            val buffer = ByteArray(64 * 1024)
            var read: Int
            var done = 0L
            while (input.read(buffer).also { read = it } != -1) {
                output.write(buffer, 0, read); done += read
                if (total > 0) progress((done.toFloat() / total).coerceIn(0f, 1f))
            }
        }
    }
    check(temp.length() > 10_000_000) { "Downloaded model file appears incomplete." }
    check(temp.renameTo(target)) { "Unable to install model file." }
}

private data class Segment(val start: Double, val end: Double, val text: String)
private fun parseSegments(json: String): List<Segment> {
    val arr = JSONArray(json)
    return (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        Segment(o.optDouble("start"), o.optDouble("end"), o.optString("text").trim())
    }.filter { it.text.isNotBlank() }
}
private fun makeSrt(segments: List<Segment>): String = segments.mapIndexed { index, seg ->
    "${index + 1}\n${srtTime(seg.start)} --> ${srtTime(seg.end)}\n${seg.text}\n"
}.joinToString("\n")
private fun srtTime(sec: Double): String {
    val ms = (sec.coerceAtLeast(0.0) * 1000).toLong()
    return String.format(Locale.US, "%02d:%02d:%02d,%03d", ms / 3600000, (ms / 60000) % 60, (ms / 1000) % 60, ms % 1000)
}

private fun displayName(resolver: ContentResolver, uri: Uri): String? = resolver.query(uri, null, null, null, null)?.use { c ->
    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
}

/**
 * Android MediaCodec decode path for supported container/codecs, with mono mixdown
 * and linear resampling to the 16kHz PCM format required by Whisper.
 */
private fun decodeAudioTo16kMono(resolver: ContentResolver, uri: Uri): FloatArray {
    val extractor = MediaExtractor()
    val pfd = resolver.openFileDescriptor(uri, "r") ?: error("Cannot open media")
    extractor.setDataSource(pfd.fileDescriptor); pfd.close()
    val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
        ?: error("No audio track found in this file")
    extractor.selectTrack(track)
    val format = extractor.getTrackFormat(track)
    val mime = format.getString(MediaFormat.KEY_MIME) ?: error("Unknown audio format")
    val codec = MediaCodec.createDecoderByType(mime)
    codec.configure(format, null, null, 0); codec.start()
    val decoded = ArrayList<Float>(1024 * 1024)
    var sourceRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
    var sourceChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
    var inputDone = false; var outputDone = false
    val info = MediaCodec.BufferInfo()
    try {
        while (!outputDone) {
            if (!inputDone) {
                val inputIndex = codec.dequeueInputBuffer(10000)
                if (inputIndex >= 0) {
                    val buffer = codec.getInputBuffer(inputIndex) ?: error("Decoder input buffer missing")
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, extractor.sampleFlags)
                        extractor.advance()
                    }
                }
            }
            val outIndex = codec.dequeueOutputBuffer(info, 10000)
            if (outIndex >= 0) {
                val out = codec.getOutputBuffer(outIndex)
                if (info.size > 0 && out != null) {
                    val outFmt = codec.outputFormat
                    sourceRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    sourceChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    out.position(info.offset); out.limit(info.offset + info.size)
                    val bytes = ByteArray(info.size); out.get(bytes)
                    var i = 0
                    while (i + 1 < bytes.size) {
                        var sum = 0f
                        for (ch in 0 until sourceChannels) {
                            val offset = i + ch * 2
                            if (offset + 1 < bytes.size) {
                                val value = ((bytes[offset].toInt() and 0xff) or (bytes[offset + 1].toInt() shl 8)).toShort()
                                sum += value / 32768f
                            }
                        }
                        decoded.add(sum / sourceChannels)
                        i += sourceChannels * 2
                    }
                }
                outputDone = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                codec.releaseOutputBuffer(outIndex, false)
            } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val outFmt = codec.outputFormat
                sourceRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                sourceChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            }
        }
    } finally {
        runCatching { codec.stop() }; codec.release(); extractor.release()
    }
    check(decoded.isNotEmpty()) { "No decoded audio data" }
    if (sourceRate == 16000) return decoded.toFloatArray()
    val outCount = (decoded.size.toLong() * 16000 / sourceRate).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    val resampled = FloatArray(outCount)
    val scale = sourceRate.toDouble() / 16000.0
    for (i in resampled.indices) {
        val pos = i * scale; val a = pos.toInt().coerceIn(0, decoded.lastIndex); val b = (a + 1).coerceAtMost(decoded.lastIndex)
        val f = (pos - a).toFloat()
        resampled[i] = decoded[a] * (1 - f) + decoded[b] * f
    }
    return resampled
}
