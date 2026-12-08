package com.example.sathi

import android.Manifest
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val Ground = Color(0xFF0F1320)
private val Muted = Color(0xFFA9B1C7)
private val Accent = Color(0xFF7C9CFF)
private val Light = Color(0xFFF2F4FA)

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private var heard by mutableStateOf("")
    private var answer by mutableStateOf("")
    private var listening by mutableStateOf(false)
    private var banglaMode by mutableStateOf(false)
    private lateinit var assistant: Assistant

    private val needed = arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)

    private val perms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r[Manifest.permission.RECORD_AUDIO] == true || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen()
        else answer = "Microphone permission is needed."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this) { tts?.language = Locale.getDefault() }
        assistant = Assistant(this) { tts?.speak(it, TextToSpeech.QUEUE_FLUSH, null, "sathi") }
        setContent { Screen() }
        if (fromAssist(intent)) listen()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (fromAssist(intent)) listen()
    }

    private fun fromAssist(i: Intent?) = i?.getBooleanExtra("auto", false) == true || i?.action == Intent.ACTION_ASSIST

    private fun listen() {
        if (needed.any { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED && permsAsked) { startRecognizer(); return }
            permsAsked = true; perms.launch(needed); return
        }
        startRecognizer()
    }
    private var permsAsked = false

    private fun startRecognizer() {
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(r: Bundle) {
                    listening = false
                    heard = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (heard.isNotEmpty()) process(heard)
                }
                override fun onError(error: Int) { listening = false; answer = "Didn't catch that. Tap and try again." }
                override fun onReadyForSpeech(p: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(p: Bundle?) {}
                override fun onEvent(t: Int, p: Bundle?) {}
            })
            val lang = if (banglaMode) "bn-BD" else "en-IN"
            startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
            })
        }
        listening = true
    }

    /** Like Siri's default: alarms work on the lock screen, everything personal asks you to unlock first. */
    private fun process(text: String) {
        val km = getSystemService(KeyguardManager::class.java)
        if (km.isKeyguardLocked && assistant.needsUnlock(text)) {
            answer = "Unlock your phone to continue."
            km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() { answer = assistant.handle(text) }
                override fun onDismissCancelled() { answer = "Cancelled." }
            })
        } else answer = assistant.handle(text)
    }

    @Composable
    private fun Screen() {
        MaterialTheme(colorScheme = darkColorScheme(background = Ground, surface = Ground, primary = Accent)) {
            Column(
                Modifier.fillMaxSize().background(Ground).padding(24.dp, 56.dp, 24.dp, 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(if (listening) "SATHI · LISTENING" else "SATHI", color = Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(if (heard.isEmpty()) "Tap the orb and speak" else "\"$heard\"", color = Light, fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(180.dp).clip(CircleShape)
                            .background(Brush.radialGradient(listOf(Color(0xFFB7C8FF), Accent, Color(0xFF3B4FD8))))
                            .semantics { contentDescription = "Start listening" }
                            .clickable { listen() }
                    )
                }
                if (answer.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Accent).padding(20.dp)) {
                        Text(answer, color = Ground, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                OutlinedButton(onClick = { banglaMode = !banglaMode }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(if (banglaMode) "Speech: বাংলা (tap for English)" else "Speech: English / Banglish (tap for বাংলা)", color = Light)
                }
                OutlinedButton(onClick = { startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Set Sathi as default assistant", color = Light)
                }
                OutlinedButton(onClick = { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Allow WhatsApp message access", color = Light)
                }
            }
        }
    }

    override fun onDestroy() { recognizer?.destroy(); tts?.shutdown(); super.onDestroy() }
}
