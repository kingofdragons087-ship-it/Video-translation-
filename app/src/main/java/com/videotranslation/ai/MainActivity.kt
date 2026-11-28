package com.videotranslation.ai

import android.content.ContentResolver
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
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.CheckCircle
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
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

private val Ink = Color(0xFF090D18)
private val Panel = Color(0xFF141C2C)
private val Accent = Color(0xFF8B7CFF)
private val TextMain = Color(0xFFF3F5FA)
private val TextMuted = Color(0xFF9BA8BD)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { VideoTranslationScreen(contentResolver) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoTranslationScreen(resolver: ContentResolver) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("vtai", 0) }
    var server by remember { mutableStateOf(prefs.getString("server", "http://10.0.2.2:8000") ?: "http://10.0.2.2:8000") }
    var showSettings by remember { mutableStateOf(false) }
    var fileUri by remember { mutableStateOf<Uri?>(null) }
    var fileName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Ready to extract subtitles.") }
    var resultSrt by remember { mutableStateOf<ByteArray?>(null) }
    var outputName by remember { mutableStateOf("subtitle.en.srt") }
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            fileUri = uri
            fileName = queryName(resolver, uri) ?: "selected_media"
            resultSrt = null
            message = "File selected. Ready to process."
        }
    }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-subrip")) { uri ->
        if (uri != null && resultSrt != null) {
            scope.launch {
                withContext(Dispatchers.IO) { resolver.openOutputStream(uri)?.use { it.write(resultSrt!!) } }
                message = "SRT saved successfully."
            }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Ink, surface = Panel)) {
        Box(Modifier.fillMaxSize().background(Ink)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 20.dp), horizontalAlignment = Alignment.Center) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("VIDEO", color = TextMuted, fontSize = 12.sp, letterSpacing = 3.sp)
                        Text("TRANSLATION AI", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 23.sp)
                    }
                    IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.Settings, "Settings", tint = TextMuted) }
                }
                Spacer(Modifier.height(30.dp))
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.Center) {
                        Icon(Icons.Default.Subtitles, null, tint = Accent, modifier = Modifier.size(54.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("AI Subtitle Extractor", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text("Convert speech into timed English SRT subtitles", color = TextMuted, fontSize = 13.sp)
                        Spacer(Modifier.height(24.dp))
                        OutlinedButton(onClick = { picker.launch(arrayOf("video/*", "audio/*")) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                            Icon(Icons.Default.CloudUpload, null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (fileName.isBlank()) "Choose video or audio" else "Choose another file")
                        }
                        if (fileName.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Text(fileName, color = TextMain, fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(20.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Target language", color = TextMuted, modifier = Modifier.weight(1f))
                            Surface(color = Color(0xFF252E43), shape = RoundedCornerShape(10.dp)) {
                                Text("English", color = TextMain, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                        Button(onClick = {
                            val uri = fileUri
                            if (uri == null || busy) return@Button
                            busy = true
                            message = "Uploading and processing with AI…"
                            resultSrt = null
                            scope.launch {
                                try {
                                    val data = withContext(Dispatchers.IO) { extractSrt(resolver, uri, fileName, server) }
                                    resultSrt = data.bytes
                                    outputName = data.filename
                                    message = "Subtitles are ready. Save the SRT file."
                                } catch (e: Exception) {
                                    message = e.message ?: "Failed to process file."
                                } finally { busy = false }
                            }
                        }, enabled = fileUri != null && !busy, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) {
                            Text("Extract English SRT", fontWeight = FontWeight.Bold)
                        }
                        if (busy) {
                            Spacer(Modifier.height(18.dp))
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(message, color = if (resultSrt != null) Color(0xFF69D7A5) else TextMuted, fontSize = 13.sp)
                        if (resultSrt != null) {
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = { saveLauncher.launch(outputName) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                                Icon(Icons.Default.CheckCircle, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Save SRT")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text("Supported: video and audio files • English subtitles", color = TextMuted, fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                Text("AI processing requires a configured server", color = TextMuted, fontSize = 12.sp)
            }
            if (showSettings) {
                AlertDialog(onDismissRequest = { showSettings = false }, title = { Text("AI Server") }, text = {
                    Column {
                        Text("Enter the URL of the Whisper server.", fontSize = 13.sp)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(value = server, onValueChange = { server = it }, label = { Text("Server URL") }, singleLine = true)
                    }
                }, confirmButton = { TextButton(onClick = { prefs.edit().putString("server", server.trim().trimEnd('/')).apply(); server = server.trim().trimEnd('/'); showSettings = false }) { Text("Save") } }, dismissButton = { TextButton(onClick = { showSettings = false }) { Text("Cancel") } })
            }
        }
    }
}

private data class SrtResult(val bytes: ByteArray, val filename: String)

private fun queryName(resolver: ContentResolver, uri: Uri): String? = resolver.query(uri, null, null, null, null)?.use { cursor ->
    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
    if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
}

private fun extractSrt(resolver: ContentResolver, uri: Uri, originalName: String, server: String): SrtResult {
    val boundary = "Boundary-${UUID.randomUUID()}"
    val connection = (URL(server.trimEnd('/') + "/api/extract").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 30000
        readTimeout = 60 * 60 * 1000
        doOutput = true
        setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
    }
    val output = connection.outputStream
    output.write("--$boundary\r\nContent-Disposition: form-data; name=\"target_language\"\r\n\r\nen\r\n".toByteArray())
    val safeName = originalName.replace("\"", "_").replace("\r", "").replace("\n", "")
    output.write("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"$safeName\"\r\nContent-Type: application/octet-stream\r\n\r\n".toByteArray())
    resolver.openInputStream(uri)?.use { input ->
        val buffer = ByteArray(8192)
        while (true) { val n = input.read(buffer); if (n < 0) break; output.write(buffer, 0, n) }
    } ?: error("Cannot open selected file.")
    output.write("\r\n--$boundary--\r\n".toByteArray())
    output.flush()
    output.close()
    val code = connection.responseCode
    if (code !in 200..299) {
        val err = connection.errorStream?.bufferedReader()?.readText().orEmpty()
        connection.disconnect()
        error("Server error $code: ${err.take(500)}")
    }
    val bytes = connection.inputStream.use { it.readBytes() }
    val disposition = connection.getHeaderField("Content-Disposition").orEmpty()
    val filename = Regex("filename=?\"?([^;\"\r\n]+)\"?", RegexOption.IGNORE_CASE).find(disposition)?.groupValues?.get(1)?.trim() ?: originalName.substringBeforeLast('.', originalName) + ".en.srt"
    connection.disconnect()
    return SrtResult(bytes, filename)
}
