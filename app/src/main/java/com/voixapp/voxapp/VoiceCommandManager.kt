package com.voixapp.voxapp

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class VoiceCommandManager(
    private val context: Context,
    private val onListeningStateChanged: (Boolean) -> Unit,
    private val onCommand: (VoiceCommand) -> Unit,
    private val onUtterance: (String) -> Unit,
) : RecognitionListener {

    enum class VoiceCommand {
        PLAY,
        PAUSE,
        STOP,
        NEXT,
        PREVIOUS,
    }

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private var language = "fr-FR"
    private val handler = Handler(Looper.getMainLooper())
    private var lastUtterance: String = ""

    fun start() {
        if (isListening) return
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            onListeningStateChanged(false)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onListeningStateChanged(false)
            return
        }
        val recognizer = speechRecognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also {
            it.setRecognitionListener(this)
            speechRecognizer = it
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        }
        recognizer.startListening(intent)
        isListening = true
        onListeningStateChanged(true)
    }

    fun stop() {
        isListening = false
        try {
            speechRecognizer?.stopListening()
        } catch (e: Exception) {
        }
        onListeningStateChanged(false)
    }

    fun destroy() {
        stop()
        try {
            speechRecognizer?.destroy()
        } catch (e: Exception) {
        }
        speechRecognizer = null
    }

    fun setLanguage(languageTag: String) {
        language = languageTag
    }

    override fun onBeginningOfSpeech() {
    }

    override fun onBufferReceived(buffer: ByteArray?) {
    }

    override fun onEndOfSpeech() {
    }

    override fun onError(error: Int) {
        if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
            handler.postDelayed({
                if (isListening) {
                    start()
                }
            }, 300)
        }
    }

    override fun onEvent(eventType: Int, params: Bundle?) {
    }

    override fun onPartialResults(partialResults: Bundle?) {
        handlePartialResults(partialResults)
    }

    override fun onReadyForSpeech(params: Bundle?) {
    }

    override fun onResults(results: Bundle?) {
        handleResults(results)
        if (isListening) {
            start()
        }
    }

    override fun onRmsChanged(rmsdB: Float) {
    }

    private fun handleResults(results: Bundle?) {
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
        val text = matches.firstOrNull()?.trim() ?: return
        handleUtterance(text)
    }

    private fun handlePartialResults(partialResults: Bundle?) {
        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
        val text = matches.firstOrNull()?.trim() ?: return
        handleUtterance(text)
    }

    private fun handleUtterance(text: String) {
        lastUtterance = text
        onUtterance(text)
        val normalized = text.lowercase()
        val command = when {
            normalized.contains("suivant", ignoreCase = true) || normalized.contains("next", ignoreCase = true) -> VoiceCommand.NEXT
            normalized.contains("précédent", ignoreCase = true) ||
                normalized.contains("precedent", ignoreCase = true) ||
                normalized.contains("previous", ignoreCase = true) -> VoiceCommand.PREVIOUS
            normalized.contains("pause", ignoreCase = true) -> VoiceCommand.PAUSE
            normalized.contains("stop", ignoreCase = true) ||
                normalized.contains("arrête", ignoreCase = true) ||
                normalized.contains("arrete", ignoreCase = true) -> VoiceCommand.STOP
            normalized.contains("lecture", ignoreCase = true) || normalized.contains("play", ignoreCase = true) -> VoiceCommand.PLAY
            else -> return
        }
        stop()
        onCommand(command)
    }
}
