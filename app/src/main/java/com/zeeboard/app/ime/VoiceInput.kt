package com.zeeboard.app.ime

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.icu.text.Transliterator
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.zeeboard.app.VoicePermissionActivity
import com.zeeboard.app.settings.KeyboardSettings

/** Offline script conversion (Urdu/Hindi/Arabic/Cyrillic... to Latin letters) using the on-device ICU engine. */
object Transliteration {
    private val toLatin: Transliterator? by lazy {
        runCatching { Transliterator.getInstance("Any-Latin; Latin-ASCII") }.getOrNull()
    }

    fun toRoman(text: String): String = runCatching { toLatin?.transliterate(text) ?: text }.getOrDefault(text)
}

/**
 * Voice typing through Android's system speech recognizer. Zeeboard itself holds no INTERNET permission;
 * recognition runs in the device's speech service (set "prefer offline" to use downloaded language packs).
 */
class VoiceInput(
    private val context: Context,
    private val onText: (String) -> Unit,
    private val onStatus: (listening: Boolean, message: String?) -> Unit
) {
    private var recognizer: SpeechRecognizer? = null
    private var transliterate = false

    val isListening: Boolean get() = recognizer != null

    fun start(settings: KeyboardSettings) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            onStatus(false, "Allow microphone access")
            context.startActivity(
                Intent(context, VoicePermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onStatus(false, "Speech recognition unavailable")
            return
        }
        stop()
        transliterate = settings.voiceTransliterate
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = onStatus(true, "Listening…")
            override fun onBeginningOfSpeech() = onStatus(true, "Listening…")
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() = onStatus(true, "Processing…")
            override fun onError(error: Int) {
                release()
                onStatus(false, errorText(error))
            }
            override fun onResults(results: Bundle?) {
                val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                release()
                onStatus(false, null)
                if (!best.isNullOrBlank()) {
                    val text = if (transliterate) Transliteration.toRoman(best) else best
                    onText("$text ")
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    onStatus(true, if (transliterate) Transliteration.toRoman(partial) else partial)
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        recognizer = sr
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, settings.voiceLanguage)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, settings.voicePreferOffline)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        sr.startListening(intent)
        onStatus(true, "Listening…")
    }

    fun stop() {
        recognizer?.stopListening()
        release()
        onStatus(false, null)
    }

    fun destroy() = release()

    private fun release() {
        recognizer?.destroy()
        recognizer = null
    }

    private fun errorText(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn't catch that"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Allow microphone access"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Language pack needed (try offline mode)"
        SpeechRecognizer.ERROR_AUDIO -> "Microphone error"
        else -> "Voice input failed"
    }
}
