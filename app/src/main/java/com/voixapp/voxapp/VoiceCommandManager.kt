package com.voixapp.voxapp

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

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
    private var listeningRequested = false
    private var recognitionActive = false
    private var commandHandledForUtterance = false
    private var language = "fr-FR"
    private val handler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val restartListeningRunnable = Runnable { startListening() }
    private var systemStreamMutedByUs = false
    private val restoreSystemVolumeRunnable = Runnable {
        if (systemStreamMutedByUs) {
            audioManager.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0)
            systemStreamMutedByUs = false
        }
    }

    fun start() {
        if (listeningRequested) return
        listeningRequested = true
        startListening()
    }

    private fun startListening() {
        if (!listeningRequested || recognitionActive) return
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            listeningRequested = false
            onUtterance("Permission micro requise")
            onListeningStateChanged(false)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            listeningRequested = false
            onUtterance("Reconnaissance vocale indisponible")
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
        commandHandledForUtterance = false
        try {
            muteSystemSoundDuringStart()
            recognizer.startListening(intent)
            recognitionActive = true
            onListeningStateChanged(true)
        } catch (error: IllegalStateException) {
            restoreSystemVolumeRunnable.run()
            recognitionActive = false
            Log.w(TAG, "Speech recognizer could not start; retrying", error)
            onUtterance("Erreur de reconnaissance : ${error.message ?: "micro occupé"}")
            scheduleRestart()
        }
    }

    fun stop() {
        listeningRequested = false
        recognitionActive = false
        handler.removeCallbacks(restartListeningRunnable)
        handler.removeCallbacks(restoreSystemVolumeRunnable)
        restoreSystemVolumeRunnable.run()
        try {
            speechRecognizer?.cancel()
        } catch (error: IllegalStateException) {
            Log.w(TAG, "Speech recognizer could not be cancelled", error)
        }
        onListeningStateChanged(false)
        onUtterance("Écoute arrêtée")
    }

    fun destroy() {
        stop()
        try {
            speechRecognizer?.destroy()
        } catch (error: IllegalStateException) {
            Log.w(TAG, "Speech recognizer could not be destroyed", error)
        }
        speechRecognizer = null
    }

    fun setLanguage(languageTag: String) {
        language = languageTag
    }

    override fun onBeginningOfSpeech() {
        commandHandledForUtterance = false
    }

    override fun onBufferReceived(buffer: ByteArray?) {
    }

    override fun onEndOfSpeech() {
    }

    override fun onError(error: Int) {
        if (!listeningRequested) return
        recognitionActive = false
        if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
            onUtterance("En écoute... (FR / EN)")
            scheduleRestart()
            return
        }
        val description = when (error) {
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "micro occupé"
            else -> "erreur de reconnaissance"
        }
        onUtterance("Erreur vocale $error : $description")
        scheduleRestart()
    }

    override fun onEvent(eventType: Int, params: Bundle?) {
    }

    override fun onPartialResults(partialResults: Bundle?) {
        if (!listeningRequested) return
        handlePartialResults(partialResults)
    }

    override fun onReadyForSpeech(params: Bundle?) {
    }

    override fun onResults(results: Bundle?) {
        if (!listeningRequested) return
        handleResults(results)
        recognitionActive = false
        scheduleRestart()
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
        onUtterance(text)
        val normalized = text.lowercase(Locale.ROOT)
        val command = when {
            normalized.contains("suivant") || normalized.contains("next") -> VoiceCommand.NEXT
            normalized.contains("précédent") ||
                normalized.contains("precedent") ||
                normalized.contains("précédente") ||
                normalized.contains("precedente") ||
                normalized.contains("retour") ||
                normalized.contains("previous") ||
                normalized.contains("back") -> VoiceCommand.PREVIOUS
            normalized.contains("pause") -> VoiceCommand.PAUSE
            normalized.contains("stop") ||
                normalized.contains("arrête") ||
                normalized.contains("arrete") -> VoiceCommand.STOP
            normalized.contains("lecture") || normalized.contains("play") -> VoiceCommand.PLAY
            else -> return
        }
        if (commandHandledForUtterance) return
        commandHandledForUtterance = true
        onCommand(command)
    }

    private fun scheduleRestart() {
        handler.removeCallbacks(restartListeningRunnable)
        handler.postDelayed(restartListeningRunnable, RESTART_DELAY_MS)
    }

    private fun muteSystemSoundDuringStart() {
        handler.removeCallbacks(restoreSystemVolumeRunnable)
        if (!systemStreamMutedByUs && !audioManager.isStreamMute(AudioManager.STREAM_SYSTEM)) {
            audioManager.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0)
            systemStreamMutedByUs = true
        }
        if (systemStreamMutedByUs) {
            handler.postDelayed(restoreSystemVolumeRunnable, SYSTEM_MUTE_DURATION_MS)
        }
    }

    companion object {
        private const val TAG = "VoiceCommandManager"
        private const val RESTART_DELAY_MS = 150L
        private const val SYSTEM_MUTE_DURATION_MS = 350L
    }
}
