package com.weekplan.reminders.assistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.StringRes
import com.weekplan.reminders.R

/**
 * Manages voice-to-text dictation using Android's native SpeechRecognizer
 * with English and Arabic input support.
 */
class VoiceChatController(
    context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onPartialText: (String) -> Unit,
    private val onFinalText: (String) -> Unit,
    private val onVoiceMessage: (Int) -> Unit,
) {
    private val appContext = context.applicationContext

    private var recognizer: SpeechRecognizer? = null
    private var manualCancel = false
    private var isListening = false
    private var released = false

    fun isInlineRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(appContext)

    fun startListening(locale: VoiceLocale) {
        if (released) return

        if (!isInlineRecognitionAvailable()) {
            onVoiceMessage(R.string.assistant_voice_unavailable)
            return
        }

        val sr = recognizer ?: SpeechRecognizer.createSpeechRecognizer(appContext).also { created ->
            created.setRecognitionListener(listener)
            recognizer = created
        }

        manualCancel = false
        setListening(true)
        try {
            sr.startListening(createRecognitionIntent(locale))
        } catch (_: Exception) {
            setListening(false)
            onVoiceMessage(R.string.assistant_voice_error)
        }
    }

    fun stopListening() {
        manualCancel = true
        if (isListening) {
            runCatching { recognizer?.stopListening() }
            runCatching { recognizer?.cancel() }
            setListening(false)
        }
    }

    fun release() {
        released = true
        manualCancel = true
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
        isListening = false
    }

    private fun setListening(active: Boolean) {
        if (isListening != active) {
            isListening = active
            onListeningChanged(active)
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onEndOfSpeech() {
            // Keep UI showing listening until results or error arrive.
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (released) return
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.let(VoiceLanguage::normalizeSpokenText)
                .orEmpty()
            if (text.isNotEmpty()) {
                onPartialText(text)
            }
        }

        override fun onResults(results: Bundle?) {
            if (released) return
            setListening(false)
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.let(VoiceLanguage::normalizeSpokenText)
                .orEmpty()
            if (text.isNotEmpty()) {
                onFinalText(text)
            } else {
                onVoiceMessage(R.string.assistant_voice_no_match)
            }
        }

        override fun onError(error: Int) {
            if (released) return
            setListening(false)
            if (error == SpeechRecognizer.ERROR_CLIENT && manualCancel) return
            onVoiceMessage(errorMessageRes(error))
        }
    }

    @StringRes
    private fun errorMessageRes(error: Int): Int = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH,
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> R.string.assistant_voice_no_match
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> R.string.assistant_voice_network_error
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> R.string.assistant_voice_permission_denied
        else -> R.string.assistant_voice_error
    }

    companion object {
        fun createRecognitionIntent(locale: VoiceLocale, prompt: String? = null): Intent =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.tag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, locale.tag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                if (!prompt.isNullOrBlank()) {
                    putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
                }
            }
    }
}
