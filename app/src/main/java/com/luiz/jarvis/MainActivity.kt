package com.luiz.jarvis

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Bg = Color(0xFF080D18)
private val Panel = Color(0xFF111B2D)
private val Accent = Color(0xFF69D7FF)
private val Muted = Color(0xFF9AAAC0)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var speech: SpeechRecognizer? = null
    private var onHeard: ((String) -> Unit)? = null
    private var onStatus: ((String) -> Unit)? = null

    private val audioPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) listen() else onStatus?.invoke("Permissão do microfone negada.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        if (SpeechRecognizer.isRecognitionAvailable(this)) speech = SpeechRecognizer.createSpeechRecognizer(this)
        setContent {
            var status by remember { mutableStateOf("Pronto. Toque no microfone e fale comigo.") }
            var command by remember { mutableStateOf("") }
            var lastReply by remember { mutableStateOf("Olá, Luiz. Sou o Jarvis. Ainda estou em desenvolvimento.") }
            var listening by remember { mutableStateOf(false) }
            onStatus = { status = it }
            onHeard = { heard ->
                command = heard
                listening = false
                status = "Entendi. Processando..."
                lastReply = handle(heard)
                status = "Concluído"
            }
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Bg, surface = Panel, onBackground = Color.White, onSurface = Color.White)) {
                Surface(Modifier.fillMaxSize(), color = Bg) {
                    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("JARVIS", fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp)
                                Text("ASSISTENTE PESSOAL", fontSize = 10.sp, color = Muted, letterSpacing = 2.sp)
                            }
                            Surface(color = Color(0xFF123044), shape = RoundedCornerShape(50)) {
                                Text("v0.2", Modifier.padding(horizontal = 13.dp, vertical = 7.dp), color = Accent, fontSize = 11.sp)
                            }
                        }
                        Spacer(Modifier.height(34.dp))
                        Box(Modifier.size(190.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFF1A5774), Color(0xFF10263D), Bg))), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(126.dp).clip(CircleShape).background(Color(0xFF173A55)), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(92.dp).clip(CircleShape).background(Color(0xFF1E5875)), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Mic, contentDescription = "Jarvis", tint = Accent, modifier = Modifier.size(42.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(22.dp))
                        Text(if (listening) "ESTOU OUVINDO" else "JARVIS ONLINE", color = Accent, fontSize = 12.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text(status, color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(22.dp))
                        Surface(Modifier.fillMaxWidth(), color = Panel, shape = RoundedCornerShape(20.dp)) {
                            Column(Modifier.padding(18.dp)) {
                                Text("RESPOSTA", color = Accent, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(9.dp))
                                Text(lastReply, color = Color.White, fontSize = 15.sp, lineHeight = 22.sp)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        OutlinedTextField(
                            value = command, onValueChange = { command = it }, modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Escreva um comando...", color = Muted) }, singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            trailingIcon = { IconButton(onClick = { if (command.isNotBlank()) { lastReply = handle(command); status = "Concluído" } }) { Icon(Icons.Default.Send, contentDescription = "Enviar", tint = Accent) } },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Accent, unfocusedBorderColor = Color(0xFF29384D), focusedTextColor = Color.White, unfocusedTextColor = Color.White),
                            keyboardActions = KeyboardActions(onDone = { if (command.isNotBlank()) lastReply = handle(command) })
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = {
                                if (listening) { speech?.stopListening(); listening = false; status = "Parei de ouvir." }
                                else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { listening = true; status = "Estou ouvindo..."; listen() }
                                else audioPermission.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if (listening) Color(0xFF8C3544) else Color(0xFF126080))
                        ) {
                            Icon(if (listening) Icons.Default.Stop else Icons.Default.Mic, contentDescription = null)
                            Spacer(Modifier.width(9.dp))
                            Text(if (listening) "PARAR" else "FALAR COM JARVIS", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("CONTROLE POR VOZ • EM DESENVOLVIMENTO", color = Color(0xFF65758C), fontSize = 9.sp, letterSpacing = 1.3.sp)
                    }
                }
            }
        }
    }

    private fun listen() {
        val recognizer = speech ?: run { onStatus?.invoke("Reconhecimento de voz indisponível neste aparelho."); return }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (heard.isBlank()) onStatus?.invoke("Não consegui entender. Tente falar novamente.") else onHeard?.invoke(heard)
            }
            override fun onError(error: Int) {
                onStatus?.invoke(when (error) {
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Falha na conexão para reconhecer a voz."
                    SpeechRecognizer.ERROR_AUDIO -> "Problema no microfone."
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Não entendi. Tente novamente."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permita o uso do microfone."
                    else -> "O reconhecimento falhou. Tente de novo."
                })
            }
            override fun onReadyForSpeech(params: Bundle?) { onStatus?.invoke("Pode falar.") }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { onStatus?.invoke("Analisando o que você falou...") }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        recognizer.startListening(intent)
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale("pt", "BR")), Normalizer.Form.NFD).replace("\\p{Mn}+".toRegex(), "").trim()

    private fun handle(raw: String): String {
        val q = normalize(raw)
        val reply = when {
            "whatsapp" in q -> openApp("com.whatsapp", "Abrindo o WhatsApp.")
            "tiktok" in q -> openApp("com.zhiliaoapp.musically", "Abrindo o TikTok.")
            "youtube" in q -> openApp("com.google.android.youtube", "Abrindo o YouTube.")
            "instagram" in q -> openApp("com.instagram.android", "Abrindo o Instagram.")
            "roblox" in q -> openApp("com.roblox.client", "Abrindo o Roblox.")
            "configuracao" in q -> { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)); "Abrindo as configurações." }
            "que horas" in q || "horario" in q -> "Agora são " + SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(Date()) + "."
            q.startsWith("pesquisa ") || q.startsWith("pesquise ") || q.startsWith("procura ") || q.startsWith("procure ") -> {
                val term = raw.substringAfter(" ", "").trim()
                if (term.isBlank()) "O que você quer que eu pesquise?" else {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(term))))
                    "Pesquisando por $term."
                }
            }
            "quem e voce" in q -> "Sou o Jarvis, seu assistente pessoal. Ainda estou recebendo melhorias."
            else -> "Ainda não consigo executar isso. Minha inteligência artificial e o controle avançado do celular ainda serão adicionados."
        }
        speak(reply)
        return reply
    }

    private fun openApp(pkg: String, message: String): String {
        val candidates = if (pkg == "com.whatsapp") listOf("com.whatsapp", "com.whatsapp.w4b") else listOf(pkg)
        for (candidate in candidates) {
            val launch = packageManager.getLaunchIntentForPackage(candidate)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(launch)
                return if (candidate == "com.whatsapp.w4b") "Abrindo o WhatsApp Business." else message
            }
        }

        // Fallback: search visible launcher activities by their displayed app name.
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = packageManager.queryIntentActivities(launcherIntent, PackageManager.MATCH_DEFAULT_ONLY)
        val targetName = when (pkg) {
            "com.whatsapp" -> "whatsapp"
            "com.zhiliaoapp.musically" -> "tiktok"
            "com.google.android.youtube" -> "youtube"
            "com.instagram.android" -> "instagram"
            "com.roblox.client" -> "roblox"
            else -> pkg.substringAfterLast('.')
        }
        val match = matches.firstOrNull {
            it.loadLabel(packageManager).toString().lowercase(Locale.ROOT).contains(targetName)
        }
        if (match != null) {
            val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(match.activityInfo.packageName, match.activityInfo.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launch)
            return message
        }
        return "Não consegui localizar o aplicativo. Confira se ele está instalado neste perfil do celular."
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis-" + System.currentTimeMillis())
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        val engine = tts ?: return
        val result = engine.setLanguage(Locale("pt", "BR"))
        engine.setSpeechRate(0.94f)
        engine.setPitch(0.96f)
        val voices: List<Voice> = engine.voices?.filter { it.locale.language == "pt" && it.locale.country == "BR" }.orEmpty()
        voices.maxByOrNull { it.quality }?.let { engine.voice = it }
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            onStatus?.invoke("Instale uma voz em português do Brasil nas configurações de texto para fala.")
        }
    }

    override fun onDestroy() {
        speech?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
