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
        val context = this
        val scope = rememberCoroutineScope()
        val prefs = remember { getSharedPreferences("kinetic_prefs", MODE_PRIVATE) }
        var apiKey by remember { mutableStateOf(prefs.getString("gemini_key", "") ?: "") }
        var showKey by remember { mutableStateOf(false) }
        var assistantOn by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var language by remember { mutableStateOf("Hindi") }
        var question by remember { mutableStateOf("") }
        var response by remember { mutableStateOf("नमस्ते! मैं AI KINETIC ASSISTANT हूँ। अपना सवाल लिखें या माइक्रोफोन दबाकर बोलें।") }
        var status by remember { mutableStateOf("Assistant बंद है") }

        fun submitQuestion(text: String) {
            if (apiKey.isBlank()) {
                response = "पहले Gemini API Key डालें और Save Key दबाएँ।"
                return
            }
            scope.launch {
                busy = true
                response = askGemini(apiKey, text)
                busy = false
                speak(response, language)
            }
        }

        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) beginListening(language, ::submitQuestion)
            else status = "Microphone permission नहीं मिली"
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
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("AI KINETIC", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                            Text("ASSISTANT", color = KineticCyan, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                        }
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = KineticMuted)
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = KineticPanel), shape = RoundedCornerShape(24.dp)) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("VOICE CONTROL", color = KineticMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(if (assistantOn) "Assistant is ON" else "Assistant is OFF", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                    Text(status, color = KineticMuted, fontSize = 12.sp)
                                }
                                Switch(checked = assistantOn, onCheckedChange = {
                                    assistantOn = it
                                    status = if (it) "Ready — microphone दबाकर बोलें" else "Assistant बंद है"
                                    if (!it) speechRecognizer?.cancel()
                                })
                            }
                            Button(
                                onClick = {
                                    if (!assistantOn) {
                                        Toast.makeText(context, "पहले Assistant ON करें", Toast.LENGTH_SHORT).show()
                                    } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                        beginListening(language, ::submitQuestion)
                                    } else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                },
                                modifier = Modifier.fillMaxWidth().height(54.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = KineticCyan, contentColor = KineticNavy)
                            ) {
                                Icon(Icons.Default.Mic, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("TAP TO SPEAK", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = KineticPanel), shape = RoundedCornerShape(24.dp)) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("GEMINI API CONFIGURATION", color = KineticMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                value = apiKey,
                                onValueChange = { apiKey = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Gemini API Key") },
                                singleLine = true,
                                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = { TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "HIDE" else "SHOW") } }
                            )
                            Button(
                                onClick = {
                                    prefs.edit().putString("gemini_key", apiKey.trim()).apply()
                                    response = "API Key इस डिवाइस पर सेव हो गई। अब टेस्ट के लिए सवाल भेजें।"
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("SAVE API KEY") }
                            Text("अपनी API Key किसी के साथ साझा न करें।", color = KineticMuted, fontSize = 11.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Voice language", color = Color.White, modifier = Modifier.weight(1f))
                                FilterChip(selected = language == "Hindi", onClick = { language = "Hindi" }, label = { Text("हिन्दी") })
                                Spacer(Modifier.width(6.dp))
                                FilterChip(selected = language == "English", onClick = { language = "English" }, label = { Text("English") })
                            }
                        }
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = KineticPanel), shape = RoundedCornerShape(24.dp)) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("ASK KINETIC", color = KineticMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            OutlinedTextField(value = question, onValueChange = { question = it }, modifier = Modifier.fillMaxWidth(), label = { Text("अपना सवाल लिखें") })
                            Button(
                                onClick = { if (question.isNotBlank()) submitQuestion(question) },
                                enabled = !busy && question.isNotBlank(),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (busy) "जवाब तैयार हो रहा है…" else "SEND TO GEMINI") }
                            Text(response, color = Color.White, fontSize = 14.sp)
                        }
                    }
                    Text("QUICK COMMANDS", color = KineticMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickButton("YouTube") { openAppOrWeb("com.google.android.youtube", "https://www.youtube.com") }
                        QuickButton("Instagram") { openAppOrWeb("com.instagram.android", "https://www.instagram.com") }
                        QuickButton("Chrome") { openAppOrWeb("com.android.chrome", "https://www.google.com") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickButton("Settings") { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) }
                        QuickButton("Web Search") { searchWeb(question.ifBlank { "Google" }) }
                        QuickButton("YouTube Search") { searchYouTube(question.ifBlank { "trending videos" }) }
                    }
                    Text("माइक्रोफोन केवल आपके बटन दबाने और अनुमति देने पर चालू होता है। यह शुरुआती संस्करण हमेशा बैकग्राउंड में नहीं सुनता।", color = KineticMuted, fontSize = 11.sp)
                }
            }
        }
    }

    @Composable
    private fun QuickButton(label: String, onClick: () -> Unit) {
        OutlinedButton(onClick = onClick, modifier = Modifier.width(104.dp)) {
            Text(label, fontSize = 10.sp, maxLines = 1)
        }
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
            val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=" + key.trim()
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20000
                readTimeout = 30000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val body = JSONObject().put("contents", JSONArray().put(
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            )).toString()
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val payload = stream.bufferedReader().use { it.readText() }
            val json = JSONObject(payload)
            if (code !in 200..299 || json.has("error")) {
                "Gemini API Error ($code): " + json.optJSONObject("error")?.optString("message", "Request failed")
            } else {
                json.getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts").getJSONObject(0)
                    .optString("text", "कोई जवाब नहीं मिला।")
            }
        } catch (error: Exception) {
            "कनेक्शन में समस्या: " + (error.message ?: "Unknown error")
        } finally {
            connection?.disconnect()
        }
    }
}
