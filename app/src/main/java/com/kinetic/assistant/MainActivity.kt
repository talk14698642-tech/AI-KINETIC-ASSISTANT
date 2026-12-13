package com.kinetic.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private val KineticNavy = Color(0xFF0B1220)
private val KineticPanel = Color(0xFF151F32)
private val KineticCyan = Color(0xFF35C8F4)
private val KineticMuted = Color(0xFF9BAAC0)
private const val GEMINI_MODEL = "gemini-3.8-flash"

class MainActivity : ComponentActivity() {
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this) { result ->
            if (result == TextToSpeech.SUCCESS) tts?.language = Locale("hi", "IN")
        }
        setContent { AssistantScreen() }
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }

    @Composable
    private fun AssistantScreen() {
        val scope = rememberCoroutineScope()
        val prefs = remember { getSharedPreferences("kinetic_prefs", MODE_PRIVATE) }
        var apiKey by remember { mutableStateOf(prefs.getString("gemini_key", "") ?: "") }
        var configured by remember { mutableStateOf(apiKey.isNotBlank()) }
        var showSettings by remember { mutableStateOf(!configured) }
        var showKey by remember { mutableStateOf(false) }
        var assistantOn by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var language by remember { mutableStateOf(prefs.getString("voice_language", "Hindi") ?: "Hindi") }
        var question by remember { mutableStateOf("") }
        var response by remember { mutableStateOf("नमस्ते! AI KINETIC तैयार है। बोलें या अपना सवाल लिखें।") }
        var status by remember { mutableStateOf("Assistant बंद है") }

        fun submitQuestion(text: String) {
            if (apiKey.isBlank()) {
                response = "पहले Settings में Gemini API Key सेव करें।"
                showSettings = true
                return
            }
            scope.launch {
                busy = true
                response = "Gemini से जवाब लिया जा रहा है…"
                response = askGemini(apiKey, text)
                busy = false
                speak(response, language)
            }
        }

        fun handleVoiceCommand(raw: String) {
            val command = raw.trim()
            val c = command.lowercase(Locale.ROOT)
            when {
                c.contains("open youtube") || c.contains("यूट्यूब खोल") || c == "youtube" ->
                    openAppOrWeb("com.google.android.youtube", "https://www.youtube.com")
                c.contains("open instagram") || c.contains("इंस्टाग्राम खोल") || c == "instagram" ->
                    openAppOrWeb("com.instagram.android", "https://www.instagram.com")
                c.contains("open chrome") || c.contains("क्रोम खोल") || c == "chrome" ->
                    openAppOrWeb("com.android.chrome", "https://www.google.com")
                c.contains("open settings") || c.contains("सेटिंग खोल") ->
                    startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
                c.startsWith("search ") || c.startsWith("सर्च ") || c.startsWith("खोजो ") -> {
                    val q = command.substringAfter(' ').trim()
                    if (q.isNotBlank()) searchWeb(q) else submitQuestion(command)
                }
                c.contains("youtube search") || c.contains("यूट्यूब पर खोज") -> {
                    val q = command.substringAfter("search", "").trim().ifBlank { command }
                    searchYouTube(q)
                }
                else -> submitQuestion(command)
            }
        }

        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) beginListening(language, ::handleVoiceCommand)
            else status = "Microphone permission नहीं मिली"
        }

        fun startVoice() {
            if (!assistantOn) {
                status = "पहले START ASSISTANT दबाएँ"
                return
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                beginListening(language, ::handleVoiceCommand)
            } else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }

        MaterialTheme(colorScheme = darkColorScheme(
            primary = KineticCyan,
            background = KineticNavy,
            surface = KineticPanel,
            onBackground = Color.White,
            onSurface = Color.White
        )) {
            Surface(Modifier.fillMaxSize(), color = KineticNavy) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("AI KINETIC", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                            Text("ASSISTANT", color = KineticCyan, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                        }
                        if (configured) {
                            IconButton(onClick = { showSettings = !showSettings }) {
                                Icon(Icons.Default.Settings, contentDescription = "Settings", tint = KineticMuted)
                            }
                        }
                    }

                    if (showSettings || !configured) {
                        Card(colors = CardDefaults.cardColors(containerColor = KineticPanel), shape = RoundedCornerShape(24.dp)) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Text("INITIAL SETUP", color = KineticCyan, fontWeight = FontWeight.Bold)
                                Text("पहले Gemini API Key और Voice Language सेट करें। सेव करने के बाद मुख्य कंट्रोल खुलेंगे।", color = KineticMuted, fontSize = 13.sp)
                                OutlinedTextField(
                                    value = apiKey,
                                    onValueChange = { apiKey = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("Gemini API Key") },
                                    singleLine = true,
                                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = { TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "HIDE" else "SHOW") } }
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Voice language", color = Color.White, modifier = Modifier.weight(1f))
                                    FilterChip(selected = language == "Hindi", onClick = { language = "Hindi" }, label = { Text("हिन्दी") })
                                    Spacer(Modifier.width(8.dp))
                                    FilterChip(selected = language == "English", onClick = { language = "English" }, label = { Text("English") })
                                }
                                Button(
                                    onClick = {
                                        if (apiKey.isBlank()) {
                                            response = "कृपया Gemini API Key डालें।"
                                        } else {
                                            prefs.edit().putString("gemini_key", apiKey.trim())
                                                .putString("voice_language", language).apply()
                                            configured = true
                                            showSettings = false
                                            response = "सेटअप सेव हो गया। अब START ASSISTANT दबाएँ।"
                                            status = "सेटअप पूरा — Assistant शुरू करने के लिए तैयार"
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().height(62.dp),
                                    shape = RoundedCornerShape(18.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = KineticCyan, contentColor = KineticNavy)
                                ) { Text("SAVE & CONTINUE", fontWeight = FontWeight.Black, fontSize = 17.sp) }
                                Text("अपनी API Key किसी के साथ साझा न करें।", color = KineticMuted, fontSize = 11.sp)
                            }
                        }
                    }

                    if (configured && !showSettings) {
                        Card(colors = CardDefaults.cardColors(containerColor = KineticPanel), shape = RoundedCornerShape(26.dp)) {
                            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Text("VOICE CONTROL CENTER", color = KineticMuted, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text(if (assistantOn) "KINETIC IS ACTIVE" else "READY TO START", color = if (assistantOn) KineticCyan else Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                                Text(status, color = KineticMuted, fontSize = 13.sp)
                                Button(
                                    onClick = {
                                        assistantOn = !assistantOn
                                        status = if (assistantOn) "Assistant चालू है — अब बोलने के लिए नीचे MIC दबाएँ" else "Assistant बंद है"
                                        if (!assistantOn) speechRecognizer?.cancel()
                                    },
                                    modifier = Modifier.fillMaxWidth().height(82.dp),
                                    shape = RoundedCornerShape(22.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = if (assistantOn) Color(0xFFE45B68) else KineticCyan, contentColor = if (assistantOn) Color.White else KineticNavy)
                                ) {
                                    Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(28.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Text(if (assistantOn) "STOP ASSISTANT" else "START ASSISTANT", fontSize = 20.sp, fontWeight = FontWeight.Black)
                                }
                                Button(
                                    onClick = { startVoice() },
                                    enabled = assistantOn && !busy,
                                    modifier = Modifier.fillMaxWidth().height(72.dp),
                                    shape = RoundedCornerShape(20.dp)
                                ) {
                                    Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(26.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text("TAP TO SPEAK", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                }
                                Text("उदाहरण: “YouTube खोलो”, “Chrome खोलो”, “सर्च मौसम” या कोई सवाल पूछें।", color = KineticMuted, fontSize = 12.sp)
                            }
                        }

                        Card(colors = CardDefaults.cardColors(containerColor = KineticPanel), shape = RoundedCornerShape(24.dp)) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = KineticCyan)
                                    Spacer(Modifier.width(8.dp))
                                    Text("ASK KINETIC", color = KineticMuted, fontWeight = FontWeight.Bold)
                                }
                                OutlinedTextField(
                                    value = question,
                                    onValueChange = { question = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("अपना सवाल लिखें") }
                                )
                                Button(
                                    onClick = { if (question.isNotBlank()) submitQuestion(question) },
                                    enabled = !busy && question.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth().height(58.dp)
                                ) { Text(if (busy) "जवाब तैयार हो रहा है…" else "ASK GEMINI", fontWeight = FontWeight.Bold) }
                                Text(response, color = Color.White, fontSize = 14.sp)
                            }
                        }

                        Text("QUICK LAUNCH", color = KineticMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                BigQuickButton("YouTube", Modifier.weight(1f)) { openAppOrWeb("com.google.android.youtube", "https://www.youtube.com") }
                                BigQuickButton("Instagram", Modifier.weight(1f)) { openAppOrWeb("com.instagram.android", "https://www.instagram.com") }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                BigQuickButton("Chrome", Modifier.weight(1f)) { openAppOrWeb("com.android.chrome", "https://www.google.com") }
                                BigQuickButton("Settings", Modifier.weight(1f)) { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                BigQuickButton("Web Search", Modifier.weight(1f)) { searchWeb(question.ifBlank { "Google" }) }
                                BigQuickButton("YouTube Search", Modifier.weight(1f)) { searchYouTube(question.ifBlank { "trending videos" }) }
                            }
                        }
                    }
                    Text("माइक्रोफोन केवल आपके बटन दबाने और अनुमति देने पर सुनता है। यह संस्करण लगातार बैकग्राउंड में नहीं सुनता।", color = KineticMuted, fontSize = 11.sp)
                }
            }
        }
    }

    @Composable
    private fun BigQuickButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier.height(62.dp),
            shape = RoundedCornerShape(18.dp)
        ) { Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
    }

    private fun beginListening(language: String, onResult: (String) -> Unit) {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "इस डिवाइस पर Speech Recognition उपलब्ध नहीं है", Toast.LENGTH_LONG).show()
            return
        }
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (language == "Hindi") "hi-IN" else "en-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                Toast.makeText(this@MainActivity, "आवाज़ समझ नहीं आई। फिर कोशिश करें।", Toast.LENGTH_SHORT).show()
            }
            override fun onResults(results: Bundle?) {
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!spoken.isNullOrBlank()) onResult(spoken)
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        speechRecognizer?.startListening(intent)
    }

    private fun speak(text: String, language: String) {
        tts?.language = if (language == "Hindi") Locale("hi", "IN") else Locale.US
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "kinetic-response")
    }

    private fun openAppOrWeb(packageName: String, fallback: String) {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        if (launch != null) startActivity(launch)
        else startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(fallback)))
    }

    private fun searchWeb(query: String) {
        startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/search?q=" + android.net.Uri.encode(query))))
    }

    private fun searchYouTube(query: String) {
        startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/results?search_query=" + android.net.Uri.encode(query))))
    }

    private suspend fun askGemini(key: String, prompt: String): String = withContext(Dispatchers.IO) {
        if (key.isBlank()) return@withContext "पहले Gemini API Key डालें।"
        var connection: HttpURLConnection? = null
        try {
            val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$GEMINI_MODEL:generateContent?key=" + key.trim()
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20000
                readTimeout = 45000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val body = JSONObject().put("contents", JSONArray().put(
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            )).toString()
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val payload = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = JSONObject(payload.ifBlank { "{}" })
            if (code !in 200..299 || json.has("error")) {
                val message = json.optJSONObject("error")?.optString("message", "Request failed") ?: "Request failed"
                "Gemini API Error ($code): $message"
            } else {
                json.optJSONArray("candidates")?.optJSONObject(0)
                    ?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)
                    ?.optString("text") ?: "Gemini से जवाब नहीं मिला।"
            }
        } catch (error: Exception) {
            "कनेक्शन में समस्या: " + (error.message ?: "Unknown error")
        } finally {
            connection?.disconnect()
        }
    }
}
