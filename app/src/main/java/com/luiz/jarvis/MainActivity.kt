package com.luiz.jarvis

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var speech: SpeechRecognizer? = null
    private var onHeard: ((String) -> Unit)? = null
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) listen()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        if (SpeechRecognizer.isRecognitionAvailable(this)) speech = SpeechRecognizer.createSpeechRecognizer(this)
        setContent {
            var status by remember { mutableStateOf("Pronto para ajudar.") }
            var command by remember { mutableStateOf("") }
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text("JARVIS", style = MaterialTheme.typography.headlineLarge)
                        Spacer(Modifier.height(12.dp))
                        Text(status)
                        Spacer(Modifier.height(24.dp))
                        OutlinedTextField(value = command, onValueChange = { command = it }, label = { Text("Diga ou escreva um comando") }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { handle(command) }, modifier = Modifier.fillMaxWidth()) { Text("Executar") }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            onHeard = { heard -> command = heard; handle(heard) }
                            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen()
                            else permission.launch(Manifest.permission.RECORD_AUDIO)
                            status = "Ouvindo..."
                        }, modifier = Modifier.fillMaxWidth()) { Text("Falar com Jarvis") }
                    }
                }
            }
        }
    }
    private fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
        }
        speech?.setRecognitionListener(object : android.speech.RecognitionListener {
            override fun onResults(results: Bundle?) { onHeard?.invoke(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()) }
            override fun onError(error: Int) { speak("Não consegui entender. Tente novamente.") }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        speech?.startListening(intent)
    }
    private fun handle(raw: String) {
        val q = raw.lowercase(Locale("pt", "BR"))
        when {
            "whatsapp" in q -> openApp("com.whatsapp", "Abrindo WhatsApp.")
            "tiktok" in q -> openApp("com.zhiliaoapp.musically", "Abrindo TikTok.")
            "youtube" in q -> openApp("com.google.android.youtube", "Abrindo YouTube.")
            "configurações" in q || "configuracoes" in q -> { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)); speak("Abrindo configurações.") }
            "que horas" in q || "horário" in q -> speak("Agora são " + java.text.SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(java.util.Date()))
            "quem é você" in q || "quem e voce" in q -> speak("Sou o Jarvis, seu assistente pessoal.")
            else -> speak("Ainda estou aprendendo esse comando. Por enquanto, posso abrir WhatsApp, TikTok, YouTube e configurações.")
        }
    }
    private fun openApp(pkg: String, msg: String) {
        val launch = packageManager.getLaunchIntentForPackage(pkg)
        if (launch != null) { startActivity(launch); speak(msg) } else speak("Não encontrei esse aplicativo instalado.")
    }
    private fun speak(text: String) { tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis") }
    override fun onInit(status: Int) { tts?.language = Locale("pt", "BR") }
    override fun onDestroy() { speech?.destroy(); tts?.shutdown(); super.onDestroy() }
}
