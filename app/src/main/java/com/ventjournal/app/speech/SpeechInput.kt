package com.ventjournal.app.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

enum class SpeechError { Unavailable, PermissionDenied, NoMatch, Downloading, Other }

/** Voice typing. Implementations must never send audio off the phone. */
interface Speech {
    fun isAvailable(): Boolean
    fun start(onText: (String) -> Unit, onError: (SpeechError) -> Unit)
    fun stop()
}

object SpeechText {
    fun append(existing: String, recognized: String): String = when {
        recognized.isBlank() -> existing
        existing.isBlank() -> recognized.trim()
        existing.endsWith(" ") || existing.endsWith("\n") -> existing + recognized.trim()
        else -> existing + " " + recognized.trim()
    }

    fun message(error: SpeechError): String? = when (error) {
        SpeechError.Unavailable -> "Voice typing isn't available on this phone. You can still type."
        SpeechError.PermissionDenied -> "Microphone permission is off. You can turn it on in Settings, or keep typing."
        SpeechError.NoMatch -> "I didn't catch that. Try again, or type it."
        SpeechError.Downloading -> "Getting voice typing ready to work offline. Try again in a minute."
        SpeechError.Other -> "Voice typing stopped. You can try again or type."
    }
}

/**
 * Uses ONLY the on-device recognizer (createOnDeviceSpeechRecognizer), never the default
 * recognizer, which may stream audio to a server. Audio is never written to disk.
 */
class SpeechInput(private val context: Context) : Speech {
    private var recognizer: SpeechRecognizer? = null

    override fun isAvailable(): Boolean = SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    override fun start(onText: (String) -> Unit, onError: (SpeechError) -> Unit) {
        if (!isAvailable()) { onError(SpeechError.Unavailable); return }
        stop()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (text.isNullOrBlank()) onError(SpeechError.NoMatch) else onText(text)
                stop()
            }
            override fun onError(error: Int) {
                val mapped = when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechError.PermissionDenied
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechError.NoMatch
                    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE, SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> {
                        runCatching { r.triggerModelDownload(intent) }
                        SpeechError.Downloading
                    }
                    else -> SpeechError.Other
                }
                onError(mapped)
                stop()
            }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        r.startListening(intent)
    }

    override fun stop() {
        recognizer?.let { runCatching { it.cancel() }; it.destroy() }
        recognizer = null
    }
}
