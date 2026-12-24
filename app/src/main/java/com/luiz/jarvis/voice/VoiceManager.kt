package com.luiz.jarvis.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Voz pt-BR: SpeechRecognizer (ouvir) + TextToSpeech (falar).
 * Callbacks sempre resetam o estado em erro/fim — corrigido da v0.2.
 * Usar na thread principal.
 */
class VoiceManager(
    private val context: Context,
    private val onPartial: (String) -> Unit,
    private val onResult: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onError: (String) -> Unit
) {
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    var listening: Boolean = false
        private set

    fun initTts() {
        if (tts != null) return
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = tts?.setLanguage(Locale("pt", "BR"))
                ttsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                    result != TextToSpeech.LANG_NOT_SUPPORTED
                // melhor voz pt-BR disponível no aparelho
                try {
                    val voice = tts?.voices
                        ?.filter { it.locale.language == "pt" }
                        ?.maxByOrNull { it.quality }
                    if (voice != null) tts?.voice = voice
                } catch (e: Exception) { /* mantém a voz padrão */ }
            }
        }
    }

    fun speak(text: String, rate: Float) {
        if (!ttsReady) return
        // não lê markdown/URLs em voz alta
        val clean = text
            .replace(Regex("https?://\\S+"), "link")
            .replace(Regex("[#*_`>]"), "")
            .take(600)
        tts?.setSpeechRate(rate)
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
    }

    fun stopSpeaking() {
        tts?.stop()
    }

    fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("Reconhecimento de voz não disponível neste aparelho.")
            return
        }
        stopSpeaking()
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer?.setRecognitionListener(listener)
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            recognizer?.startListening(intent)
            setListening(true)
        } catch (e: Exception) {
            setListening(false)
            onError("Não consegui iniciar o microfone: ${e.message}")
        }
    }

    fun stopListening() {
        try { recognizer?.cancel() } catch (e: Exception) { /* já parado */ }
        setListening(false)
    }

    private fun setListening(value: Boolean) {
        if (listening != value) {
            listening = value
            onListeningChanged(value)
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) { setListening(true) }
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() { setListening(false) }

        override fun onError(error: Int) {
            setListening(false)
            val message = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH -> "Não entendi. Tenta de novo, falando perto do celular."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Não ouvi nada. Toca no microfone e fala."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                    "Permissão de microfone negada. Libera em Configurações > Apps > Jarvis."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "Sem internet pro reconhecimento de voz agora."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Microfone ocupado, espera um segundo."
                else -> "Erro no reconhecimento de voz (código $error)."
            }
            onError(message)
        }

        override fun onResults(results: Bundle?) {
            setListening(false)
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
            if (!text.isNullOrBlank()) onResult(text) else onError("Não entendi. Tenta de novo.")
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
            if (!text.isNullOrBlank()) onPartial(text)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    fun shutdown() {
        stopListening()
        recognizer?.destroy()
        recognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        ttsReady = false
    }
}
