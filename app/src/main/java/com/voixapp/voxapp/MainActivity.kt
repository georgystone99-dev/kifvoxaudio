package com.voixapp.voxapp

import android.media.audiofx.Equalizer
import android.os.Bundle
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class AppDestination {
    Player,
    Equalizer,
    CarMode,
    Themes,
    Timer,
    Settings,
}

class MainActivity : ComponentActivity() {

    lateinit var mediaRepository: MediaRepository
    lateinit var trialManager: TrialManager
    lateinit var voiceCommandManager: VoiceCommandManager

    val isPlayingState = mutableStateOf(false)
    val currentTrackState = mutableStateOf<Track?>(null)
    val voiceListeningState = mutableStateOf(false)

    var equalizer: Equalizer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mediaRepository = MediaRepository(this)
        trialManager = TrialManager(this)
        trialManager.startTrial()
        voiceCommandManager = VoiceCommandManager(
            context = this,
            onListeningStateChanged = { listening ->
                voiceListeningState.value = listening
                mediaRepository.setDuckingEnabled(listening)
            },
            onCommand = { command -> handleVoiceCommand(command) },
        )
        setContent {
            VoxApp(
                tracks = mediaRepository.getTracks(),
                currentTrack = currentTrackState.value,
                isPlaying = isPlayingState.value,
                isVoiceListening = voiceListeningState.value,
                trialExpired = trialManager.isTrialExpired(),
                onPlayPause = { handlePlayPause() },
                onNext = { handleNextTrack() },
                onPrevious = { handlePreviousTrack() },
                onStop = { handleStopPlayback() },
                onTrackSelect = { track -> handleTrackSelect(track) },
                onVoiceToggle = { handleVoiceToggle() },
                onBandLevelChange = { band, level -> applyEqualizer(band, level) },
                onLanguageChange = { languageTag -> voiceCommandManager.setLanguage(languageTag) },
                trialManager = trialManager,
            )
        }
    }

    override fun onDestroy() {
        voiceCommandManager.destroy()
        mediaRepository.release()
        super.onDestroy()
    }

    fun handlePlayPause() {
        if (isPlayingState.value) {
            mediaRepository.pause()
            isPlayingState.value = false
            stopVoiceListening()
        } else {
            currentTrackState.value?.let { track ->
                mediaRepository.play(track)
                currentTrackState.value = track
                isPlayingState.value = true
                startVoiceListening()
            }
        }
    }

    fun handleNextTrack() {
        mediaRepository.next()
        currentTrackState.value = mediaRepository.getCurrentTrack()
    }

    fun handlePreviousTrack() {
        mediaRepository.previous()
        currentTrackState.value = mediaRepository.getCurrentTrack()
    }

    fun handleStopPlayback() {
        mediaRepository.stop()
        isPlayingState.value = false
        stopVoiceListening()
    }

    fun handleTrackSelect(track: Track) {
        mediaRepository.play(track)
        currentTrackState.value = track
        isPlayingState.value = true
        startVoiceListening()
    }

    fun handleVoiceToggle() {
        if (voiceListeningState.value) stopVoiceListening() else startVoiceListening()
    }

    fun handleVoiceCommand(command: VoiceCommandManager.VoiceCommand) {
        if (trialManager.isTrialExpired()) {
            return
        }
        when (command) {
            VoiceCommandManager.VoiceCommand.PLAY -> if (!isPlayingState.value) playCurrentTrack()
            VoiceCommandManager.VoiceCommand.PAUSE -> pausePlayback()
            VoiceCommandManager.VoiceCommand.STOP -> stopPlayback()
            VoiceCommandManager.VoiceCommand.NEXT -> handleNextTrack()
            VoiceCommandManager.VoiceCommand.PREVIOUS -> handlePreviousTrack()
        }
    }

    fun playCurrentTrack() {
        val track = mediaRepository.getCurrentTrack() ?: return
        mediaRepository.play(track)
        currentTrackState.value = track
        isPlayingState.value = true
    }

    fun pausePlayback() {
        mediaRepository.pause()
        isPlayingState.value = false
    }

    fun stopPlayback() {
        mediaRepository.stop()
        isPlayingState.value = false
    }

    fun startVoiceListening() {
        if (trialManager.isTrialExpired()) {
            return
        }
        voiceCommandManager.start()
    }

    fun stopVoiceListening() {
        voiceCommandManager.stop()
    }

    fun applyEqualizer(band: Int, level: Int) {
        val eq = equalizer ?: Equalizer(0, mediaRepository.audioSessionId).also { equalizer = it }.also { it.setEnabled(true) }
        eq.setBandLevel(band.toShort(), level.toShort())
    }
}

@Composable
fun VoxApp(
    tracks: List<Track>,
    currentTrack: Track?,
    isPlaying: Boolean,
    isVoiceListening: Boolean,
    trialExpired: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onStop: () -> Unit,
    onTrackSelect: (Track) -> Unit,
    onVoiceToggle: () -> Unit,
    onBandLevelChange: (Int, Int) -> Unit,
    onLanguageChange: (String) -> Unit,
    trialManager: TrialManager,
) {
    var destination by remember { mutableStateOf(AppDestination.Player) }
    var isMenuOpen by remember { mutableStateOf(false) }
    var equalizerLevels by remember { mutableStateOf(listOf(0, 0, 0, 0, 0)) }
    var isCarMode by remember { mutableStateOf(false) }
    var darkTheme by remember { mutableStateOf(true) }
    var sleepTimerMinutes by remember { mutableStateOf(0) }
    var unlocked by remember { mutableStateOf(trialManager.isLifetimeUnlocked()) }
    var language by remember { mutableStateOf("fr-FR") }

    MaterialTheme(
        colorScheme = if (darkTheme) darkColorScheme() else lightColorScheme(),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        ) {
            when (destination) {
                AppDestination.Player -> PlayerScreen(
                    tracks = tracks,
                    currentTrack = currentTrack,
                    isPlaying = isPlaying,
                    isVoiceListening = isVoiceListening,
                    trialExpired = trialExpired,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onStop = onStop,
                    onTrackSelect = onTrackSelect,
                    onVoiceToggle = onVoiceToggle,
                )
                AppDestination.Equalizer -> EqualizerScreen(
                    levels = equalizerLevels,
                    onBandLevelChange = onBandLevelChange,
                )
                AppDestination.CarMode -> CarModeScreen(
                    isCarMode = isCarMode,
                    onToggleCarMode = { isCarMode = !isCarMode },
                )
                AppDestination.Themes -> ThemesScreen(
                    darkTheme = darkTheme,
                    onToggleTheme = { darkTheme = !darkTheme },
                )
                AppDestination.Timer -> TimerScreen(
                    minutes = sleepTimerMinutes,
                    onSetMinutes = { sleepTimerMinutes = it },
                )
                AppDestination.Settings -> SettingsScreen(
                    trialExpired = trialManager.isTrialExpired(),
                    trialRemainingMillis = trialManager.getTrialRemainingMillis(),
                    unlocked = unlocked,
                    onUnlock = { code ->
                        trialManager.unlockWithOfflineCode(code).also { ok -> if (ok) unlocked = true }
                    },
                    language = language,
                    onLanguageChange = onLanguageChange,
                )
            }
            VoxMenu(
                modifier = Modifier.align(Alignment.TopStart),
                expanded = isMenuOpen,
                onDismiss = { isMenuOpen = false },
                onSelectDestination = { destination = it; isMenuOpen = false },
            )
        }
    }
}

@Composable
fun PlayerScreen(
    tracks: List<Track>,
    currentTrack: Track?,
    isPlaying: Boolean,
    isVoiceListening: Boolean,
    trialExpired: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onStop: () -> Unit,
    onTrackSelect: (Track) -> Unit,
    onVoiceToggle: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.size(16.dp))
        Text(
            text = "VoxApp",
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(
            text = if (isVoiceListening) "Reconnaissance vocale en cours" else "Pret a ecouter",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(modifier = Modifier.size(24.dp))

        Box(
            modifier = Modifier
                .size(220.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = currentTrack?.title ?: "Aucune lecture",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleLarge,
            )
        }

        Spacer(modifier = Modifier.size(8.dp))
        Text(
            text = "${currentTrack?.title ?: ""} - ${currentTrack?.artist ?: ""}",
            style = MaterialTheme.typography.bodyLarge,
        )

        Spacer(modifier = Modifier.size(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onPrevious) {
                Text("Precedent")
            }
            Button(onClick = onPlayPause) {
                Text(if (isPlaying) "Pause" else "Lecture")
            }
            Button(onClick = onNext) {
                Text("Suivant")
            }
            Button(onClick = onStop) {
                Text("Stop")
            }
        }

        Spacer(modifier = Modifier.size(12.dp))
        val voiceStatus = if (isVoiceListening) "Arreter l'ecoute" else "Commande vocale"
        TextButton(onClick = onVoiceToggle) {
            Text(voiceStatus)
        }

        Spacer(modifier = Modifier.size(24.dp))
        Text(
            text = "Musiques",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.size(8.dp))
        if (tracks.isEmpty()) {
            Text(
                text = "Aucune musique locale trouvée.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                items(tracks, key = { it.id }) { track ->
                    TrackListItem(
                        track = track,
                        isCurrent = track.id == currentTrack?.id,
                        onClick = { onTrackSelect(track) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackListItem(
    track: Track,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.size(12.dp))
        Column {
            Text(text = track.title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        if (isCurrent) {
            Text(text = "En cours", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun VoxMenu(
    modifier: Modifier = Modifier,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onSelectDestination: (AppDestination) -> Unit,
) {
    DropdownMenu(
        modifier = modifier,
        expanded = expanded,
        onDismissRequest = onDismiss,
    ) {
        DropdownMenuItem(text = { Text("Egaliseur") }, onClick = { onSelectDestination(AppDestination.Equalizer) })
        DropdownMenuItem(text = { Text("Mode Voiture") }, onClick = { onSelectDestination(AppDestination.CarMode) })
        DropdownMenuItem(text = { Text("Themes") }, onClick = { onSelectDestination(AppDestination.Themes) })
        DropdownMenuItem(text = { Text("Minuteur") }, onClick = { onSelectDestination(AppDestination.Timer) })
        DropdownMenuItem(text = { Text("Parametres") }, onClick = { onSelectDestination(AppDestination.Settings) })
    }
}

@Composable
fun EqualizerScreen(
    levels: List<Int>,
    onBandLevelChange: (Int, Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Equaliseur",
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(modifier = Modifier.size(16.dp))
        levels.forEachIndexed { index, level ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "Bande ${index + 1}")
                Spacer(modifier = Modifier.weight(1f))
                Button(onClick = { onBandLevelChange(index, (level - 2).coerceAtLeast(-12)) }) {
                    Text("-")
                }
                Text(text = "${level} dB")
                Button(onClick = { onBandLevelChange(index, (level + 2).coerceAtMost(12)) }) {
                    Text("+")
                }
            }
        }
        Spacer(modifier = Modifier.size(24.dp))
        Text(
            text = "Les niveaux d'egaliseur sont appliques en milliBel.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun CarModeScreen(
    isCarMode: Boolean,
    onToggleCarMode: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Mode Voiture",
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(modifier = Modifier.size(24.dp))
        Text(
            text = if (isCarMode) "Le mode voiture est actif: commandes simplifiees." else "Le mode voiture est inactif.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(modifier = Modifier.size(24.dp))
        Button(onClick = onToggleCarMode) {
            Text(if (isCarMode) "Desactiver" else "Activer")
        }
    }
}

@Composable
fun ThemesScreen(
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Themes",
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(modifier = Modifier.size(24.dp))
        Text(
            text = if (darkTheme) "Theme sombre actif" else "Theme clair actif",
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(modifier = Modifier.size(24.dp))
        Button(onClick = onToggleTheme) {
            Text(if (darkTheme) "Passer en theme clair" else "Passer en theme sombre")
        }
    }
}

@Composable
fun TimerScreen(
    minutes: Int,
    onSetMinutes: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Minuteur",
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(modifier = Modifier.size(24.dp))
        Text(
            text = "Minuteur de lecture: ${minutes} minute(s)",
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(modifier = Modifier.size(24.dp))
        Button(onClick = { onSetMinutes(if (minutes >= 60) 0 else minutes + 1) }) {
            Text("+")
        }
        Spacer(modifier = Modifier.size(8.dp))
        Button(onClick = { onSetMinutes(if (minutes <= 0) 30 else minutes - 1) }) {
            Text("-")
        }
        Spacer(modifier = Modifier.size(24.dp))
        Text(
            text = if (minutes > 0) "La lecture sera arretee automatiquement." else "Aucun minuteur actif.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun SettingsScreen(
    trialExpired: Boolean,
    trialRemainingMillis: Long,
    unlocked: Boolean,
    onUnlock: (String) -> Boolean,
    language: String,
    onLanguageChange: (String) -> Unit,
) {
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Parametres",
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(modifier = Modifier.size(16.dp))
        Text(
            text = if (unlocked) {
                "Deverrouillage a vie actif"
            } else if (trialExpired) {
                "Essai gratuit expire - Voix bloquee"
            } else {
                "Essai gratuit actif"
            },
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(
            text = if (!unlocked) "Temps restant: ${trialRemainingMillis / 1000 / 60 / 60 / 24} jour(s)" else "Voix desverrouillee a vie",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(modifier = Modifier.size(16.dp))
        OutlinedTextField(
            value = code,
            onValueChange = { code = it },
            label = { Text("Code de deverrouillage") },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.size(8.dp))
        Button(
            onClick = {
                if (onUnlock(code)) {
                    message = "Deverrouillage a vie active avec succes."
                } else {
                    message = "Code invalide."
                }
            },
        ) {
            Text("Deverrouiller a vie")
        }
        if (message != null) {
            Spacer(modifier = Modifier.size(8.dp))
            Text(text = message ?: "", style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(modifier = Modifier.size(24.dp))
        Button(
            onClick = {
                val newLanguage = if (language == "fr-FR") "en-US" else "fr-FR"
                onLanguageChange(newLanguage)
            },
        ) {
            Text(if (language == "fr-FR") "Langue: Francais (cliquer pour passer en Anglais)" else "Langue: Anglais (cliquer pour passer en Francais)")
        }
    }
}
