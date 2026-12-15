package com.voixapp.voxapp

import android.media.audiofx.Equalizer
import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ThumbUp as OutlinedThumbUp
import androidx.activity.compose.rememberLauncherForActivityResult
import coil.compose.AsyncImage

private val VoxBackground = Color(0xFF0B0718)
private val VoxDeepPurple = Color(0xFF140B29)
private val VoxCard = Color(0xFF231445)
private val VoxOrange = Color(0xFFFF6B00)
private val VoxOrangeLight = Color(0xFFFF8800)
private val VoxMuted = Color(0xFFBDB4D5)

enum class AppDestination {
    Player,
    Equalizer,
    CarMode,
    Themes,
    Timer,
    Settings,
}

enum class LibraryTab {
    Library,
    Albums,
    Folders,
    Playlists,
}

class MainActivity : ComponentActivity() {

    lateinit var mediaRepository: MediaRepository
    lateinit var trialManager: TrialManager
    lateinit var voiceCommandManager: VoiceCommandManager
    lateinit var playerViewModel: PlayerViewModel

    val voiceListeningState = mutableStateOf(false)
    val lastHeardUtteranceState = mutableStateOf("")
    val musicPermissionState = mutableStateOf(false)
    var equalizer: Equalizer? = null

    private val musicPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        musicPermissionState.value = granted
        if (granted && ::playerViewModel.isInitialized) {
            playerViewModel.loadTracks(contentResolver)
        }
        requestVoicePermission()
    }

    private val voicePermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            lastHeardUtteranceState.value = "Micro autorisé"
            startVoiceListening()
        } else {
            lastHeardUtteranceState.value = "Permission micro refusée"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startService(Intent(this, PlaybackService::class.java))
        mediaRepository = MediaRepository(this)
        trialManager = TrialManager(this)
        trialManager.startTrial()
        voiceCommandManager = VoiceCommandManager(
            context = this,
            onListeningStateChanged = { listening ->
                voiceListeningState.value = listening
                playerViewModel.setVoiceListening(listening)
                mediaRepository.setDuckingEnabled(listening)
            },
            onCommand = { command -> handleVoiceCommand(command) },
            onUtterance = { text -> lastHeardUtteranceState.value = text },
        )
        playerViewModel = PlayerViewModel(this.application, mediaRepository)
        playerViewModel.loadTracks(contentResolver = this.contentResolver)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            musicPermissionState.value = checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (!musicPermissionState.value) {
                musicPermissionLauncher.launch(Manifest.permission.READ_MEDIA_AUDIO)
            }
        } else {
            musicPermissionState.value = checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            if (!musicPermissionState.value) {
                musicPermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
        if (musicPermissionState.value) {
            requestVoicePermission()
        }
        setContent {
            VoxApp(
                playerViewModel = playerViewModel,
                trialManager = trialManager,
                onBandLevelChange = { band, level -> applyEqualizer(band, level) },
                onLanguageChange = { languageTag -> voiceCommandManager.setLanguage(languageTag) },
                onMicClick = { handleVoiceToggle() },
                musicPermissionGranted = musicPermissionState.value,
                onRequestMusicPermission = { requestMusicPermission() },
                lastHeardUtterance = lastHeardUtteranceState.value,
            )
        }
    }

    override fun onDestroy() {
        voiceCommandManager.destroy()
        mediaRepository.release()
        super.onDestroy()
    }

    fun handlePlayPause() {
        playerViewModel.playPause()
    }

    fun handleNextTrack() {
        playerViewModel.next()
    }

    fun handlePreviousTrack() {
        playerViewModel.previous()
    }

    fun handleStopPlayback() {
        playerViewModel.pause()
    }

    fun handleTrackSelect(track: Track) {
        playerViewModel.play(track)
    }

    fun handleVoiceToggle() {
        if (voiceListeningState.value) stopVoiceListening() else startVoiceListening()
    }

    fun handleVoiceCommand(command: VoiceCommandManager.VoiceCommand) {
        if (trialManager.isTrialExpired()) {
            return
        }
        when (command) {
            VoiceCommandManager.VoiceCommand.PLAY -> {
                playerViewModel.resume()
            }
            VoiceCommandManager.VoiceCommand.PAUSE -> playerViewModel.pause()
            VoiceCommandManager.VoiceCommand.STOP -> playerViewModel.pause()
            VoiceCommandManager.VoiceCommand.NEXT -> playerViewModel.next()
            VoiceCommandManager.VoiceCommand.PREVIOUS -> playerViewModel.previous()
        }
    }

    fun startVoiceListening() {
        if (trialManager.isTrialExpired()) {
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            lastHeardUtteranceState.value = "Autorisation du micro requise"
            voicePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        voiceCommandManager.start()
    }

    private fun requestVoicePermission() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startVoiceListening()
        } else {
            voicePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun stopVoiceListening() {
        voiceCommandManager.stop()
    }

    fun requestMusicPermission() {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            musicPermissionState.value = true
        } else {
            musicPermissionLauncher.launch(permission)
        }
    }

    fun applyEqualizer(band: Int, level: Int) {
        val eq = equalizer ?: Equalizer(0, mediaRepository.audioSessionId).also { equalizer = it }.also { it.setEnabled(true) }
        eq.setBandLevel(band.toShort(), level.toShort())
    }
}

@Composable
fun VoxApp(
    playerViewModel: PlayerViewModel,
    trialManager: TrialManager,
    onBandLevelChange: (Int, Int) -> Unit,
    onLanguageChange: (String) -> Unit,
    onMicClick: () -> Unit,
    musicPermissionGranted: Boolean,
    onRequestMusicPermission: () -> Unit,
    lastHeardUtterance: String,
) {
    val tracks by playerViewModel.tracks.collectAsState()
    val currentTrack by playerViewModel.currentTrack.collectAsState()
    val isPlaying by playerViewModel.isPlaying.collectAsState()
    val speed by playerViewModel.speed.collectAsState()
    val likedTrackIds by playerViewModel.likedTrackIds.collectAsState()
    val voiceListening by playerViewModel.voiceListening.collectAsState()

    var destination by remember { mutableStateOf(AppDestination.Player) }
    var isMenuOpen by remember { mutableStateOf(false) }
    var showFullPlayer by remember { mutableStateOf(false) }
    var equalizerLevels by remember { mutableStateOf(listOf(0, 0, 0, 0, 0)) }
    var isCarMode by remember { mutableStateOf(false) }
    var darkTheme by remember { mutableStateOf(true) }
    var sleepTimerMinutes by remember { mutableStateOf(0) }
    var unlocked by remember { mutableStateOf(trialManager.isLifetimeUnlocked()) }
    var language by remember { mutableStateOf("fr-FR") }

    BackHandler(enabled = showFullPlayer) { showFullPlayer = false }
    BackHandler(enabled = destination != AppDestination.Player) { destination = AppDestination.Player }

    MaterialTheme(
        colorScheme = if (darkTheme) darkColorScheme(
            background = VoxBackground,
            surface = VoxDeepPurple,
            surfaceVariant = VoxCard,
            primary = VoxOrange,
            secondary = Color(0xFFB32DFF),
            onBackground = Color.White,
            onSurface = Color.White,
            onSurfaceVariant = VoxMuted,
            onPrimary = Color.White,
        ) else lightColorScheme(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(VoxDeepPurple, VoxBackground, Color(0xFF10071B)),
                    ),
                ),
        ) {
            when (destination) {
                AppDestination.Player -> PlayerScreen(
                    playerViewModel = playerViewModel,
                    onMenuToggle = { isMenuOpen = !isMenuOpen },
                    onOpenFullPlayer = { showFullPlayer = true },
                    musicPermissionGranted = musicPermissionGranted,
                    onRequestMusicPermission = onRequestMusicPermission,
                    voiceListening = voiceListening,
                    lastHeardUtterance = lastHeardUtterance,
                    onMicClick = onMicClick,
                )
                AppDestination.Equalizer -> EqualizerScreen(
                    levels = equalizerLevels,
                    onBandLevelChange = { band, level ->
                        equalizerLevels = equalizerLevels.toMutableList().also { it[band] = level }
                        onBandLevelChange(band, level)
                    },
                    onPreset = { preset ->
                        equalizerLevels = preset
                        preset.forEachIndexed(onBandLevelChange)
                    },
                )
                AppDestination.CarMode -> CarModeScreen(
                    isCarMode = isCarMode,
                    isPlaying = isPlaying,
                    onToggleCarMode = { isCarMode = !isCarMode },
                    onPrevious = { playerViewModel.previous() },
                    onPlayPause = { playerViewModel.playPause() },
                    onNext = { playerViewModel.next() },
                )
                AppDestination.Themes -> ThemesScreen(
                    darkTheme = darkTheme,
                    onToggleTheme = { darkTheme = !darkTheme },
                )
                AppDestination.Timer -> TimerScreen(
                    minutes = sleepTimerMinutes,
                    onSetMinutes = {
                        sleepTimerMinutes = it
                        playerViewModel.setSleepTimer(it)
                    },
                )
                AppDestination.Settings -> SettingsScreen(
                    trialExpired = trialManager.isTrialExpired(),
                    trialRemainingMillis = trialManager.getTrialRemainingMillis(),
                    unlocked = unlocked,
                    onUnlock = { code ->
                        trialManager.unlockWithOfflineCode(code).also { ok -> if (ok) unlocked = true }
                    },
                    language = language,
                    onLanguageChange = {
                        language = it
                        onLanguageChange(it)
                    },
                )
            }
            VoxMenu(
                modifier = Modifier.align(Alignment.TopStart),
                expanded = isMenuOpen,
                onDismiss = { isMenuOpen = false },
                onSelectDestination = { destination = it; isMenuOpen = false },
            )
            if (showFullPlayer) {
                FullPlayerSheet(
                    playerViewModel = playerViewModel,
                    voiceListening = voiceListening,
                    lastHeardUtterance = lastHeardUtterance,
                    onMicClick = onMicClick,
                    onClose = { showFullPlayer = false },
                )
            }
        }
    }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    playerViewModel: PlayerViewModel,
    onMenuToggle: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    musicPermissionGranted: Boolean,
    onRequestMusicPermission: () -> Unit,
    voiceListening: Boolean,
    lastHeardUtterance: String,
    onMicClick: () -> Unit,
) {
    val context = LocalContext.current
    val tracks by playerViewModel.tracks.collectAsState()
    val currentTrack by playerViewModel.currentTrack.collectAsState()
    val isPlaying by playerViewModel.isPlaying.collectAsState()
    val likedTrackIds by playerViewModel.likedTrackIds.collectAsState()
    val playlists by playerViewModel.playlists.collectAsState()
    val queue by playerViewModel.queue.collectAsState()

    var selectedTab by remember { mutableStateOf(LibraryTab.Library) }
    var searchQuery by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var expandedMenuTrackId by remember { mutableStateOf<Long?>(null) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedTrackIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var selectionMenuExpanded by remember { mutableStateOf(false) }
    var detailName by remember { mutableStateOf<String?>(null) }
    var detailTab by remember { mutableStateOf<LibraryTab?>(null) }
    var queueSheetOpen by remember { mutableStateOf(false) }
    var editTrack by remember { mutableStateOf<Track?>(null) }
    var editTitle by remember { mutableStateOf("") }
    var editArtist by remember { mutableStateOf("") }
    var artworkKey by remember { mutableStateOf<String?>(null) }
    var artworkVersion by remember { mutableStateOf(0) }
    var artworkError by remember { mutableStateOf<String?>(null) }
    var pendingDeleteTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var playlistTracksToAdd by remember { mutableStateOf<List<Track>>(emptyList()) }
    var playlistPickerOpen by remember { mutableStateOf(false) }
    var createPlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var playlistCreationError by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val key = artworkKey
        if (uri != null && key != null) {
            try {
                ArtworkStore.save(context, key, uri)
                artworkVersion++
                artworkError = null
            } catch (error: Exception) {
                artworkError = error.message ?: "Impossible d'enregistrer cette illustration."
            }
        }
        artworkKey = null
    }

    fun chooseArtwork(key: String) {
        artworkKey = key
        imagePicker.launch("image/*")
    }

    fun openTrackEditor(track: Track) {
        editTrack = track
        editTitle = track.title
        editArtist = track.artist
    }

    BackHandler(enabled = searchOpen) { searchOpen = false }
    BackHandler(enabled = detailName != null || selectedTab != LibraryTab.Library) {
        if (detailName != null) {
            detailName = null
            detailTab = null
        } else {
            selectedTab = LibraryTab.Library
        }
    }
    BackHandler(enabled = isSelectionMode) { isSelectionMode = false; selectedTrackIds = emptySet() }

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            currentTrack?.let { track ->
                Surface(
                    color = VoxCard,
                    shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                    tonalElevation = 12.dp,
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenFullPlayer() }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrackArtwork(track, Modifier.size(54.dp), artworkVersion = artworkVersion)
                            Spacer(Modifier.size(12.dp))
                            Column(
                                modifier = Modifier.weight(1f).clickable { onOpenFullPlayer() },
                            ) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = VoxMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { playerViewModel.previous() }) {
                                Icon(Icons.Filled.SkipPrevious, "Précédent")
                            }
                            IconButton(onClick = { queueSheetOpen = true }) {
                                Icon(Icons.AutoMirrored.Filled.QueueMusic, "File d'attente", tint = VoxOrangeLight)
                            }
                            IconButton(onClick = { playerViewModel.playPause() }) {
                                Icon(
                                    if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    if (isPlaying) "Pause" else "Lecture",
                                    tint = VoxOrangeLight,
                                )
                            }
                            IconButton(onClick = { playerViewModel.next() }) {
                                Icon(Icons.Filled.SkipNext, "Suivant")
                            }
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(Brush.horizontalGradient(listOf(VoxOrange, VoxOrangeLight, Color(0xFFB32DFF)))),
                        )
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onMenuToggle) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Menu", tint = Color.White)
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            modifier = Modifier.padding(end = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            listOf(14, 25, 34, 20).forEachIndexed { index, barHeight ->
                                Box(
                                    Modifier
                                        .width(4.dp)
                                        .height(barHeight.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (index % 2 == 0) VoxOrange else Color(0xFFFFB000)),
                                )
                            }
                        }
                        Text("Kif", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text("Vox", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = VoxOrange)
                    }
                    Text("VOTRE MUSIQUE, VOTRE VOIX", fontSize = 8.sp, color = VoxMuted, letterSpacing = 1.4.sp)
                }
                IconButton(onClick = { searchOpen = !searchOpen }) {
                    Icon(
                        imageVector = if (searchOpen) Icons.Filled.Close else Icons.Filled.Search,
                        contentDescription = "Recherche",
                        tint = Color.White,
                    )
                }
                Surface(
                    modifier = Modifier.size(42.dp).clickable(onClick = onMicClick),
                    shape = RoundedCornerShape(50),
                    color = if (voiceListening) VoxOrange.copy(alpha = 0.24f) else VoxCard,
                    border = androidx.compose.foundation.BorderStroke(1.dp, VoxOrange),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Mic, "Commandes vocales", tint = VoxOrangeLight)
                    }
                }
                if (isSelectionMode) {
                    IconButton(onClick = { selectionMenuExpanded = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Actions de sélection", tint = VoxOrange)
                    }
                }
            }

            if (searchOpen) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    label = { Text("Rechercher un titre, un artiste…", color = Color.White) },
                    textStyle = TextStyle(color = Color.White),
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    Triple(LibraryTab.Library, "Bibliothèque", Icons.Filled.LibraryMusic),
                    Triple(LibraryTab.Albums, "Albums", Icons.Filled.Album),
                    Triple(LibraryTab.Folders, "Dossiers", Icons.Filled.Folder),
                    Triple(LibraryTab.Playlists, "Playlists", Icons.AutoMirrored.Filled.QueueMusic),
                ).forEach { (tab, label, icon) ->
                    CategoryTile(
                        modifier = Modifier.weight(1f),
                        label = label,
                        icon = icon,
                        selected = selectedTab == tab,
                        onClick = {
                            selectedTab = tab
                            detailName = null
                            detailTab = null
                        },
                    )
                }
            }

            MicIndicator(
                voiceListening = voiceListening,
                lastHeardUtterance = lastHeardUtterance,
                onMicClick = onMicClick,
            )

            if (isSelectionMode) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${selectedTrackIds.size} sélectionnée(s)", modifier = Modifier.weight(1f), color = VoxOrangeLight)
                    TextButton(onClick = { isSelectionMode = false; selectedTrackIds = emptySet() }) {
                        Text("Annuler", color = VoxMuted)
                    }
                }
            }

            if (!musicPermissionGranted && selectedTab == LibraryTab.Library) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Filled.LibraryMusic, null, modifier = Modifier.size(56.dp), tint = VoxOrange)
                    Spacer(Modifier.size(16.dp))
                    Text("Votre musique vous attend", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Text(
                        "Autorisez l'accès à vos fichiers audio pour afficher votre bibliothèque.",
                        color = VoxMuted,
                        modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
                    )
                    Button(
                        onClick = onRequestMusicPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = VoxOrange),
                    ) {
                        Text("Autoriser l'accès")
                    }
                }
            } else {
                val visibleTracks = playerViewModel.searchTracks(searchQuery)
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp),
                ) {
                    when (selectedTab) {
                        LibraryTab.Library -> {
                            item {
                                SectionHeading(
                                    title = "À découvrir dans votre bibliothèque",
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    visibleTracks.take(8).forEach { track ->
                                        DiscoveryCard(track, artworkVersion) { playerViewModel.play(track, visibleTracks) }
                                    }
                                }
                                SectionHeading(
                                    title = "Votre bibliothèque",
                                    action = if (visibleTracks.isEmpty()) null else "${visibleTracks.size} titres",
                                )
                                if (visibleTracks.isNotEmpty()) {
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)) {
                                        TextButton(
                                            onClick = {
                                                playerViewModel.setShuffle(true)
                                                val allTracks = playerViewModel.tracks.value
                                                if (allTracks.isNotEmpty()) playerViewModel.play(allTracks.first(), allTracks)
                                            },
                                            colors = ButtonDefaults.textButtonColors(contentColor = VoxOrangeLight),
                                        ) {
                                            Icon(Icons.Filled.Shuffle, null)
                                            Spacer(Modifier.size(6.dp))
                                            Text("Lecture aléatoire")
                                        }
                                    }
                                }
                            }
                            if (visibleTracks.isEmpty()) {
                                item {
                                    Text(
                                        "Aucune musique trouvée.",
                                        modifier = Modifier.padding(24.dp),
                                        color = VoxMuted,
                                    )
                                }
                            } else {
                                items(visibleTracks, key = { it.id }) { track ->
                                    TrackListItem(
                                        track = track,
                                        artworkVersion = artworkVersion,
                                        isCurrent = track.id == currentTrack?.id,
                                        isLiked = likedTrackIds.contains(track.id),
                                        selected = selectedTrackIds.contains(track.id),
                                        onClick = {
                                            if (isSelectionMode) {
                                                selectedTrackIds = if (selectedTrackIds.contains(track.id)) {
                                                    selectedTrackIds - track.id
                                                } else {
                                                    selectedTrackIds + track.id
                                                }
                                            } else {
                                                playerViewModel.play(track, visibleTracks)
                                            }
                                        },
                                        onLike = { playerViewModel.toggleLike(track.id) },
                                        onLongPress = {
                                            isSelectionMode = true
                                            selectedTrackIds = selectedTrackIds + track.id
                                        },
                                        onMore = { expandedMenuTrackId = track.id },
                                    )
                                    if (expandedMenuTrackId == track.id) {
                                        TrackContextMenu(
                                            onDismiss = { expandedMenuTrackId = null },
                                            onPlayNext = { playerViewModel.playNext(track) },
                                            onQueue = { playerViewModel.addToQueue(track) },
                                            onPlaylist = { playlistTracksToAdd = listOf(track); playlistPickerOpen = true },
                                            onTag = { openTrackEditor(track) },
                                            onDelete = { pendingDeleteTracks = listOf(track) },
                                        )
                                    }
                                }
                            }
                        }
                        LibraryTab.Albums -> {
                            val groupedAlbums = tracks.groupBy { it.album }
                            val album = detailName.takeIf { detailTab == LibraryTab.Albums }
                            if (album != null) {
                                val albumTracks = groupedAlbums[album].orEmpty()
                                item {
                                    DetailHeader(
                                        title = album,
                                        subtitle = "${albumTracks.size} titre(s)",
                                        artworkKey = ArtworkStore.albumKey(album),
                                        artworkVersion = artworkVersion,
                                        onBack = { detailName = null; detailTab = null },
                                        onPlay = { albumTracks.firstOrNull()?.let { playerViewModel.play(it, albumTracks) } },
                                        onArtwork = { chooseArtwork(ArtworkStore.albumKey(album)) },
                                    )
                                }
                                items(albumTracks, key = { "album-${album}-${it.id}" }) { track ->
                                    TrackListItem(
                                        track = track,
                                        artworkVersion = artworkVersion,
                                        isCurrent = track.id == currentTrack?.id,
                                        isLiked = likedTrackIds.contains(track.id),
                                        onClick = { playerViewModel.play(track, albumTracks) },
                                        onLike = { playerViewModel.toggleLike(track.id) },
                                        onLongPress = { openTrackEditor(track) },
                                        selected = false,
                                        onMore = { expandedMenuTrackId = track.id },
                                    )
                                    if (expandedMenuTrackId == track.id) {
                                        TrackContextMenu(
                                            { expandedMenuTrackId = null },
                                            { playerViewModel.playNext(track) },
                                            { playerViewModel.addToQueue(track) },
                                            { playlistTracksToAdd = listOf(track); playlistPickerOpen = true },
                                            { openTrackEditor(track) },
                                            { pendingDeleteTracks = listOf(track) },
                                        )
                                    }
                                }
                            } else {
                                item { SectionHeading("Albums", "${groupedAlbums.size} albums") }
                                items(groupedAlbums.keys.sorted(), key = { "album-$it" }) { albumName ->
                                    val albumTracks = groupedAlbums[albumName].orEmpty()
                                    CollectionRow(
                                        title = albumName,
                                        subtitle = "${albumTracks.size} titre(s)",
                                        icon = Icons.Filled.Album,
                                        artworkKey = ArtworkStore.albumKey(albumName),
                                        artworkVersion = artworkVersion,
                                        onArtwork = { chooseArtwork(ArtworkStore.albumKey(albumName)) },
                                        onClick = {
                                            detailName = albumName
                                            detailTab = LibraryTab.Albums
                                        },
                                    )
                                }
                            }
                        }
                        LibraryTab.Folders -> {
                            val groupedFolders = tracks.groupBy { folderOf(it.uri) }
                            val folder = detailName.takeIf { detailTab == LibraryTab.Folders }
                            if (folder != null) {
                                val folderTracks = groupedFolders[folder].orEmpty()
                                item {
                                    DetailHeader(
                                        title = folder.substringAfterLast('/'),
                                        subtitle = "${folderTracks.size} fichier(s)",
                                        artworkKey = null,
                                        artworkVersion = artworkVersion,
                                        onBack = { detailName = null; detailTab = null },
                                        onPlay = { folderTracks.firstOrNull()?.let { playerViewModel.play(it, folderTracks) } },
                                    )
                                }
                                items(folderTracks, key = { "folder-${it.id}" }) { track ->
                                    TrackListItem(
                                        track = track,
                                        artworkVersion = artworkVersion,
                                        isCurrent = track.id == currentTrack?.id,
                                        isLiked = likedTrackIds.contains(track.id),
                                        onClick = { playerViewModel.play(track, folderTracks) },
                                        onLike = { playerViewModel.toggleLike(track.id) },
                                        onLongPress = { openTrackEditor(track) },
                                        onMore = { expandedMenuTrackId = track.id },
                                    )
                                    if (expandedMenuTrackId == track.id) {
                                        TrackContextMenu(
                                            { expandedMenuTrackId = null },
                                            { playerViewModel.playNext(track) },
                                            { playerViewModel.addToQueue(track) },
                                            { playlistTracksToAdd = listOf(track); playlistPickerOpen = true },
                                            { openTrackEditor(track) },
                                            { pendingDeleteTracks = listOf(track) },
                                        )
                                    }
                                }
                            } else {
                                item { SectionHeading("Dossiers", "${groupedFolders.size} dossiers") }
                                items(groupedFolders.entries.sortedBy { it.key }, key = { "folder-${it.key}" }) { (folderPath, folderTracks) ->
                                    CollectionRow(
                                        title = folderPath.substringAfterLast('/'),
                                        subtitle = "${folderTracks.size} fichier(s)",
                                        icon = Icons.Filled.Folder,
                                        onClick = {
                                            detailName = folderPath
                                            detailTab = LibraryTab.Folders
                                        },
                                    )
                                }
                            }
                        }
                        LibraryTab.Playlists -> {
                            val playlist = detailName.takeIf { detailTab == LibraryTab.Playlists }
                            if (playlist != null) {
                                val playlistTracks = if (playlist == PlayerViewModel.FAVORITES) {
                                    playerViewModel.getFavorites()
                                } else {
                                    playlists.firstOrNull { it.name == playlist }?.let(playerViewModel::getPlaylistTracks).orEmpty()
                                }
                                item {
                                    DetailHeader(
                                        title = playlist,
                                        subtitle = "${playlistTracks.size} titre(s)",
                                        artworkKey = ArtworkStore.playlistKey(playlist),
                                        artworkVersion = artworkVersion,
                                        onBack = { detailName = null; detailTab = null },
                                        onPlay = { playlistTracks.firstOrNull()?.let { playerViewModel.play(it, playlistTracks) } },
                                        onArtwork = { chooseArtwork(ArtworkStore.playlistKey(playlist)) },
                                    )
                                }
                                items(playlistTracks, key = { "playlist-$playlist-${it.id}" }) { track ->
                                    TrackListItem(
                                        track = track,
                                        artworkVersion = artworkVersion,
                                        isCurrent = track.id == currentTrack?.id,
                                        isLiked = likedTrackIds.contains(track.id),
                                        onClick = { playerViewModel.play(track, playlistTracks) },
                                        onLike = { playerViewModel.removeFromPlaylist(playlist, track) },
                                        onLongPress = { openTrackEditor(track) },
                                        onMore = { expandedMenuTrackId = track.id },
                                        actionIcon = Icons.Filled.Close,
                                        actionContentDescription = "Retirer de la playlist",
                                    )
                                    if (expandedMenuTrackId == track.id) {
                                        TrackContextMenu(
                                            { expandedMenuTrackId = null },
                                            { playerViewModel.playNext(track) },
                                            { playerViewModel.addToQueue(track) },
                                            { playlistTracksToAdd = listOf(track); playlistPickerOpen = true },
                                            { openTrackEditor(track) },
                                            { pendingDeleteTracks = listOf(track) },
                                        )
                                    }
                                }
                            } else {
                                val allPlaylists = listOf(
                                    UserPlaylist(PlayerViewModel.FAVORITES, playerViewModel.getFavorites().map { it.id }),
                                ) + playlists
                                item {
                                    SectionHeading("Playlists", "${allPlaylists.size} playlist(s)")
                                    Button(
                                        onClick = { createPlaylistDialog = true },
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = VoxOrange),
                                    ) { Text("+ Nouvelle playlist") }
                                }
                                items(allPlaylists, key = { "playlist-${it.name}" }) { item ->
                                    CollectionRow(
                                        title = item.name,
                                        subtitle = "${item.trackIds.size} titre(s)",
                                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                                        artworkKey = ArtworkStore.playlistKey(item.name),
                                        artworkVersion = artworkVersion,
                                        onArtwork = { chooseArtwork(ArtworkStore.playlistKey(item.name)) },
                                        onClick = {
                                            detailName = item.name
                                            detailTab = LibraryTab.Playlists
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isSelectionMode) {
                DropdownMenu(
                    expanded = selectionMenuExpanded,
                    onDismissRequest = { selectionMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Lire la sélection") },
                        onClick = {
                            val selectedTracks = playerViewModel.tracks.value.filter { selectedTrackIds.contains(it.id) }
                            if (selectedTracks.isNotEmpty()) playerViewModel.play(selectedTracks.first(), selectedTracks)
                            selectionMenuExpanded = false
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Ajouter à la playlist") },
                        onClick = {
                            playlistTracksToAdd = playerViewModel.tracks.value.filter { selectedTrackIds.contains(it.id) }
                            playlistPickerOpen = playlistTracksToAdd.isNotEmpty()
                            selectionMenuExpanded = false
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Supprimer") },
                        onClick = {
                            pendingDeleteTracks = playerViewModel.tracks.value.filter { selectedTrackIds.contains(it.id) }
                            selectionMenuExpanded = false
                        },
                    )
                }
            }
        }
    }

    if (queueSheetOpen) {
        ModalBottomSheet(onDismissRequest = { queueSheetOpen = false }) {
            Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                Text("File d'attente", style = MaterialTheme.typography.titleLarge, color = Color.White, modifier = Modifier.padding(20.dp))
                if (queue.isEmpty()) {
                    Text("La file d'attente est vide.", color = VoxMuted, modifier = Modifier.padding(20.dp))
                } else {
                    LazyColumn(Modifier.height(420.dp)) {
                        itemsIndexed(queue, key = { index, track -> "$index-${track.id}" }) { index, track ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .background(if (track.id == currentTrack?.id) VoxOrange.copy(alpha = 0.18f) else Color.Transparent)
                                    .clickable {
                                        playerViewModel.play(track, queue.drop(index))
                                        queueSheetOpen = false
                                    }
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TrackArtwork(track, Modifier.size(46.dp), artworkVersion = artworkVersion)
                                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                    Text(track.title, color = if (track.id == currentTrack?.id) VoxOrangeLight else Color.White, maxLines = 1)
                                    Text(track.artist, color = VoxMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                }
                                IconButton(onClick = { playerViewModel.removeFromQueue(index) }) {
                                    Icon(Icons.Filled.Close, "Retirer de la file", tint = VoxMuted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editTrack?.let { track ->
        AlertDialog(
            onDismissRequest = { editTrack = null },
            title = { Text("Informations et illustration") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = editTitle, onValueChange = { editTitle = it }, label = { Text("Titre") }, singleLine = true)
                    OutlinedTextField(value = editArtist, onValueChange = { editArtist = it }, label = { Text("Artiste") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { chooseArtwork(ArtworkStore.trackKey(track)) }) { Text("Changer l'illustration") }
                        TextButton(onClick = {
                            ArtworkStore.reset(context, ArtworkStore.trackKey(track))
                            artworkVersion++
                        }) { Text("Réinitialiser") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    playerViewModel.saveTrackDetails(track, editTitle.trim(), editArtist.trim())
                    editTrack = null
                }) { Text("Enregistrer") }
            },
            dismissButton = { TextButton(onClick = { editTrack = null }) { Text("Fermer") } },
        )
    }

    if (playlistPickerOpen && playlistTracksToAdd.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { playlistTracksToAdd = emptyList(); playlistPickerOpen = false },
            title = { Text("Ajouter à une playlist") },
            text = {
                Column {
                    TextButton(onClick = {
                        playlistTracksToAdd.forEach { playerViewModel.addToPlaylist(PlayerViewModel.FAVORITES, it) }
                        playlistTracksToAdd = emptyList()
                        playlistPickerOpen = false
                    }) { Text("Favoris") }
                    playlists.forEach { playlist ->
                        TextButton(onClick = {
                            playlistTracksToAdd.forEach { playerViewModel.addToPlaylist(playlist.name, it) }
                            playlistTracksToAdd = emptyList()
                            playlistPickerOpen = false
                        }) { Text(playlist.name) }
                    }
                    TextButton(onClick = {
                        playlistPickerOpen = false
                        createPlaylistDialog = true
                    }) { Text("+ Nouvelle playlist") }
                }
            },
            confirmButton = { TextButton(onClick = {
                playlistTracksToAdd = emptyList()
                playlistPickerOpen = false
            }) { Text("Fermer") } },
        )
    }

    if (createPlaylistDialog) {
        AlertDialog(
            onDismissRequest = {
                createPlaylistDialog = false
                newPlaylistName = ""
                playlistCreationError = null
            },
            title = { Text("Nouvelle playlist") },
            text = {
                Column {
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = {
                            newPlaylistName = it
                            playlistCreationError = null
                        },
                        label = { Text("Nom de la playlist") },
                        singleLine = true,
                    )
                    playlistCreationError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (playerViewModel.createPlaylist(newPlaylistName)) {
                        playlistTracksToAdd.forEach { playerViewModel.addToPlaylist(newPlaylistName.trim(), it) }
                        newPlaylistName = ""
                        createPlaylistDialog = false
                        playlistTracksToAdd = emptyList()
                        playlistPickerOpen = false
                        playlistCreationError = null
                    } else {
                        playlistCreationError = "Choisissez un nom non vide et différent des playlists existantes."
                    }
                }) { Text("Créer") }
            },
            dismissButton = { TextButton(onClick = {
                createPlaylistDialog = false
                newPlaylistName = ""
                playlistTracksToAdd = emptyList()
                playlistCreationError = null
            }) { Text("Annuler") } },
        )
    }

    if (pendingDeleteTracks.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingDeleteTracks = emptyList() },
            title = { Text("Supprimer de la bibliothèque ?") },
            text = { Text("Ces titres seront retirés de la bibliothèque et de la file d'attente, sans supprimer les fichiers du téléphone.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDeleteTracks.forEach(playerViewModel::removeTrack)
                    pendingDeleteTracks = emptyList()
                    isSelectionMode = false
                    selectedTrackIds = emptySet()
                }) { Text("Supprimer") }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteTracks = emptyList() }) { Text("Annuler") } },
        )
    }

    artworkError?.let { message ->
        AlertDialog(
            onDismissRequest = { artworkError = null },
            title = { Text("Illustration indisponible") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { artworkError = null }) { Text("OK") } },
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun FullPlayerSheet(
    playerViewModel: PlayerViewModel,
    voiceListening: Boolean,
    lastHeardUtterance: String,
    onMicClick: () -> Unit,
    onClose: () -> Unit,
) {
    val currentTrack by playerViewModel.currentTrack.collectAsState()
    val isPlaying by playerViewModel.isPlaying.collectAsState()
    val speed by playerViewModel.speed.collectAsState()
    val likedTrackIds by playerViewModel.likedTrackIds.collectAsState()
    val queue by playerViewModel.queue.collectAsState()
    val shuffleEnabled by playerViewModel.shuffleEnabled.collectAsState()
    var positionMs by remember { mutableStateOf(0L) }
    var showQueue by remember { mutableStateOf(false) }

    LaunchedEffect(currentTrack) {
        positionMs = 0L
        while (true) {
            positionMs = playerViewModel.getPositionMs()
            delay(500)
        }
    }

    val durationMs = playerViewModel.getDurationMs()
    val progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(VoxDeepPurple, VoxBackground, Color(0xFF10071B)),
                ),
            ),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Fermer", tint = Color.White) }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Lecture en cours", fontWeight = FontWeight.SemiBold, color = Color.White)
                    Box(
                        Modifier.padding(top = 6.dp).width(92.dp).height(3.dp).clip(RoundedCornerShape(4.dp))
                            .background(Brush.horizontalGradient(listOf(VoxOrange, VoxOrangeLight))),
                    )
                }
                IconButton(onClick = { showQueue = true }) {
                    Icon(Icons.AutoMirrored.Filled.List, "Afficher la file d'attente", tint = VoxOrangeLight)
                }
            }

            if (showQueue) {
                Spacer(Modifier.weight(1f))
            } else if (currentTrack == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Aucune musique trouvée.", style = MaterialTheme.typography.bodyLarge, color = VoxMuted)
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    TrackArtwork(
                        track = currentTrack!!,
                        modifier = Modifier.fillMaxWidth(0.88f).aspectRatio(1f),
                        large = true,
                    )
                    Spacer(Modifier.size(24.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                currentTrack!!.title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(currentTrack!!.artist, style = MaterialTheme.typography.titleMedium, color = VoxMuted)
                        }
                        IconButton(
                            onClick = { playerViewModel.toggleLike(currentTrack!!.id) },
                            modifier = Modifier.size(52.dp),
                        ) {
                            Icon(
                                if (likedTrackIds.contains(currentTrack!!.id)) Icons.Filled.ThumbUp else Icons.Outlined.OutlinedThumbUp,
                                contentDescription = "Ajouter aux favoris",
                                tint = if (likedTrackIds.contains(currentTrack!!.id)) VoxOrangeLight else Color.White,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                    Spacer(Modifier.size(24.dp))
                    Slider(
                        value = progress,
                        onValueChange = { fraction ->
                            if (durationMs > 0) playerViewModel.seekToPosition((fraction * durationMs).toLong())
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = VoxOrangeLight,
                            activeTrackColor = VoxOrange,
                            inactiveTrackColor = VoxCard,
                        ),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatPlaybackTime(positionMs), color = VoxMuted, style = MaterialTheme.typography.labelMedium)
                        Text(formatPlaybackTime(durationMs), color = VoxMuted, style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.size(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircleControl(Icons.Filled.Shuffle, "Lecture aléatoire", selected = shuffleEnabled) {
                            playerViewModel.setShuffle(!shuffleEnabled)
                        }
                        CircleControl(Icons.Filled.SkipPrevious, "Précédent") { playerViewModel.previous() }
                        Surface(
                            modifier = Modifier.size(76.dp).clickable { playerViewModel.playPause() },
                            shape = RoundedCornerShape(50),
                            color = VoxOrange,
                            shadowElevation = 14.dp,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Lecture",
                                    modifier = Modifier.size(38.dp),
                                )
                            }
                        }
                        CircleControl(Icons.Filled.SkipNext, "Suivant") { playerViewModel.next() }
                        Surface(
                            modifier = Modifier.size(54.dp).clickable { playerViewModel.cycleSpeed() },
                            shape = RoundedCornerShape(50),
                            color = VoxCard,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF6D24A5)),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("${speed}x", style = MaterialTheme.typography.labelLarge, color = Color.White)
                            }
                        }
                    }
                    Spacer(Modifier.size(24.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f).height(54.dp).clickable { showQueue = true },
                            shape = RoundedCornerShape(30.dp),
                            color = VoxCard,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF8A28BF)),
                        ) {
                            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.AutoMirrored.Filled.QueueMusic, null, tint = VoxOrangeLight)
                                Spacer(Modifier.size(8.dp))
                                Text("File d'attente", color = Color.White)
                            }
                        }
                        Surface(
                            modifier = Modifier.size(58.dp).clickable(onClick = onMicClick),
                            shape = RoundedCornerShape(50),
                            color = if (voiceListening) VoxOrange.copy(alpha = 0.25f) else VoxCard,
                            border = androidx.compose.foundation.BorderStroke(2.dp, VoxOrange),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Mic, "Commandes vocales", tint = VoxOrangeLight, modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                    if (lastHeardUtterance.isNotBlank()) {
                        Text(
                            "« $lastHeardUtterance »",
                            color = VoxMuted,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 10.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        if (showQueue) {
            ModalBottomSheet(onDismissRequest = { showQueue = false }) {
                Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                    Text("File d'attente", style = MaterialTheme.typography.titleLarge, color = Color.White, modifier = Modifier.padding(20.dp))
                    if (queue.isEmpty()) {
                        Text("La file d'attente est vide.", color = VoxMuted, modifier = Modifier.padding(20.dp))
                    } else {
                        LazyColumn(Modifier.height(420.dp)) {
                            itemsIndexed(queue, key = { index, track -> "$index-${track.id}" }) { index, track ->
                                Row(
                                    Modifier.fillMaxWidth()
                                        .background(if (track.id == currentTrack?.id) VoxOrange.copy(alpha = 0.18f) else Color.Transparent)
                                        .clickable {
                                            playerViewModel.play(track, queue.drop(index))
                                            showQueue = false
                                        }
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TrackArtwork(track, Modifier.size(46.dp))
                                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                        Text(track.title, color = if (track.id == currentTrack?.id) VoxOrangeLight else Color.White, maxLines = 1)
                                        Text(track.artist, color = VoxMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                    }
                                    IconButton(onClick = { playerViewModel.removeFromQueue(index) }) {
                                        Icon(Icons.Filled.Close, "Retirer de la file", tint = VoxMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun folderOf(uri: String): String = uri.substringBeforeLast('/', uri)

private fun formatPlaybackTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

@Composable
fun MicIndicator(
    voiceListening: Boolean,
    lastHeardUtterance: String,
    onMicClick: () -> Unit,
) {
    var micAlpha by remember { mutableStateOf(0.4f) }
    LaunchedEffect(Unit) {
        while (true) {
            micAlpha = 1f
            delay(350)
            micAlpha = 0.4f
            delay(350)
        }
    }
    val micColor = if (voiceListening) VoxOrangeLight else VoxMuted
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onMicClick),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            shape = RoundedCornerShape(24.dp),
            color = VoxCard.copy(alpha = 0.76f),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Mic,
                    contentDescription = null,
                    tint = micColor.copy(alpha = micAlpha),
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (voiceListening) "Commandes vocales actives" else "Commandes vocales • FR / EN",
                        color = Color.White,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (lastHeardUtterance.isBlank()) "Dire une commande" else lastHeardUtterance,
                        color = VoxMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackListItem(
    track: Track,
    artworkVersion: Int = 0,
    isCurrent: Boolean,
    isLiked: Boolean,
    onClick: () -> Unit,
    onLike: () -> Unit,
    onLongPress: () -> Unit,
    selected: Boolean = false,
    onMore: (() -> Unit)? = null,
    actionIcon: ImageVector? = null,
    actionContentDescription: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongPress)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrackArtwork(track, Modifier.size(58.dp), artworkVersion = artworkVersion)
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isCurrent) VoxOrangeLight else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = VoxMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onLike, modifier = Modifier.size(40.dp)) {
            Icon(
                actionIcon ?: if (isLiked) Icons.Filled.ThumbUp else Icons.Outlined.OutlinedThumbUp,
                contentDescription = actionContentDescription
                    ?: if (isLiked) "Retirer des favoris" else "Ajouter aux favoris",
                tint = if (actionIcon != null || isLiked) VoxOrangeLight else VoxMuted,
                modifier = Modifier.size(20.dp),
            )
        }
        if (onMore != null) {
            IconButton(onClick = onMore, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Filled.MoreVert, contentDescription = "Actions", tint = VoxMuted)
            }
        } else if (selected) {
            Icon(Icons.Filled.CheckCircle, contentDescription = "Sélectionné", tint = VoxOrange)
        } else if (isCurrent) {
            Icon(Icons.Filled.PlayArrow, contentDescription = "En cours", tint = VoxOrange)
        }
    }
}

@Composable
private fun TrackContextMenu(
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onQueue: () -> Unit,
    onPlaylist: () -> Unit,
    onTag: () -> Unit,
    onDelete: () -> Unit,
) {
    DropdownMenu(expanded = true, onDismissRequest = onDismiss) {
        DropdownMenuItem(text = { Text("Lire ensuite") }, onClick = { onPlayNext(); onDismiss() })
        DropdownMenuItem(text = { Text("Ajouter à la file d'attente") }, onClick = { onQueue(); onDismiss() })
        DropdownMenuItem(text = { Text("Ajouter à une playlist") }, onClick = { onPlaylist(); onDismiss() })
        DropdownMenuItem(text = { Text("Étiquette") }, onClick = { onTag(); onDismiss() })
        DropdownMenuItem(text = { Text("Supprimer") }, onClick = { onDelete(); onDismiss() })
    }
}

@Composable
private fun TrackArtwork(
    track: Track,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    artworkVersion: Int = 0,
) {
    val context = LocalContext.current
    val palettes = listOf(
        listOf(Color(0xFF3220A0), Color(0xFF9B1DCC), Color(0xFFFF6B00)),
        listOf(Color(0xFF004D9C), Color(0xFF5117A5), Color(0xFFFF4E85)),
        listOf(Color(0xFF7C1BB8), Color(0xFF24105C), Color(0xFFFF8800)),
        listOf(Color(0xFF061C60), Color(0xFF2C1A9A), Color(0xFFFF6B00)),
    )
    val colors = palettes[Math.floorMod(track.id.hashCode(), palettes.size)]
    val artworkUri = remember(track.uri, track.album, artworkVersion) {
        ArtworkStore.get(context, ArtworkStore.trackKey(track))
            ?: ArtworkStore.get(context, ArtworkStore.albumKey(track.album))
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(if (large) 30.dp else 12.dp))
            .background(Brush.linearGradient(colors))
            .then(
                if (large) Modifier.padding(2.dp).clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF10071B), Color(0xFF311057))))
                else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (artworkUri != null) {
            AsyncImage(
                model = artworkUri,
                contentDescription = "Illustration de ${track.title}",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(
                imageVector = Icons.Filled.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(if (large) 96.dp else 26.dp),
            )
            if (large) {
                Text(
                    text = track.title.take(1).uppercase(),
                    color = VoxOrangeLight.copy(alpha = 0.7f),
                    fontSize = 76.sp,
                    fontWeight = FontWeight.Black,
                )
            }
        }
    }
}

@Composable
private fun CategoryTile(
    modifier: Modifier,
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = modifier.height(94.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = if (selected) VoxOrange else VoxCard),
        elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 8.dp else 2.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.size(5.dp))
            Text(
                label,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        }
    }
}

@Composable
private fun SectionHeading(
    title: String,
    action: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(4.dp).height(30.dp).clip(RoundedCornerShape(4.dp))
                .background(Brush.verticalGradient(listOf(VoxOrangeLight, VoxOrange))),
        )
        Text(
            title,
            modifier = Modifier.weight(1f).padding(start = 10.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (action != null) {
            Text(action, color = VoxOrangeLight, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun DiscoveryCard(track: Track, artworkVersion: Int = 0, onClick: () -> Unit) {
    Card(
        modifier = Modifier.padding(start = 14.dp, bottom = 4.dp).width(178.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = VoxCard),
    ) {
        TrackArtwork(track, Modifier.fillMaxWidth().height(154.dp), artworkVersion = artworkVersion)
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(track.title, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, color = VoxMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
    }
}

@Composable
private fun CollectionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    highlighted: Boolean = false,
    artworkKey: String? = null,
    artworkVersion: Int = 0,
    onArtwork: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkTile(
            key = artworkKey,
            modifier = Modifier.size(54.dp),
            fallbackIcon = icon,
            highlighted = highlighted,
            artworkVersion = artworkVersion,
        )
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = VoxMuted, style = MaterialTheme.typography.bodySmall)
        }
        if (onArtwork != null) {
            IconButton(onClick = onArtwork) {
                Icon(Icons.Filled.Edit, "Changer l'illustration", tint = VoxOrangeLight)
            }
        }
        if (highlighted) Icon(Icons.Filled.PlayArrow, "En cours", tint = VoxOrangeLight)
    }
}

@Composable
private fun ArtworkTile(
    key: String?,
    modifier: Modifier = Modifier,
    fallbackIcon: ImageVector = Icons.Filled.Album,
    highlighted: Boolean = false,
    artworkVersion: Int = 0,
) {
    val context = LocalContext.current
    val artworkUri = remember(key, artworkVersion) { key?.let { ArtworkStore.get(context, it) } }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    if (highlighted) listOf(VoxOrange.copy(alpha = 0.25f), VoxOrange.copy(alpha = 0.1f))
                    else listOf(VoxCard, VoxDeepPurple),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (artworkUri != null) {
            AsyncImage(
                model = artworkUri,
                contentDescription = "Illustration",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(fallbackIcon, null, tint = if (highlighted) VoxOrangeLight else Color.White)
        }
    }
}

@Composable
private fun DetailHeader(
    title: String,
    subtitle: String,
    artworkKey: String?,
    artworkVersion: Int,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onArtwork: (() -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Retour", color = VoxOrangeLight) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ArtworkTile(
                key = artworkKey,
                modifier = Modifier.size(92.dp),
                artworkVersion = artworkVersion,
            )
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 2)
                Text(subtitle, color = VoxMuted)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 12.dp)) {
            Button(onClick = onPlay, colors = ButtonDefaults.buttonColors(containerColor = VoxOrange)) {
                Icon(Icons.Filled.PlayArrow, null)
                Text("Tout lire")
            }
            if (onArtwork != null) {
                TextButton(onClick = onArtwork) { Text("Changer l'illustration", color = VoxOrangeLight) }
            }
        }
    }
}

@Composable
private fun CircleControl(
    icon: ImageVector,
    description: String,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.size(54.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = if (selected) VoxOrange.copy(alpha = 0.2f) else VoxCard,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) VoxOrange else Color(0xFF6D24A5)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, description, tint = if (selected) VoxOrangeLight else Color.White, modifier = Modifier.size(25.dp))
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
    onPreset: (List<Int>) -> Unit,
) {
    val presets = listOf(
        "Neutre" to listOf(0, 0, 0, 0, 0),
        "Basses" to listOf(8, 5, 0, -2, -3),
        "Voix" to listOf(-2, 1, 5, 4, 1),
        "Aigus" to listOf(-3, -2, 0, 4, 7),
    )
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { (name, values) ->
                TextButton(onClick = { onPreset(values) }) { Text(name) }
            }
        }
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
    isPlaying: Boolean,
    onToggleCarMode: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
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
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onPrevious, modifier = Modifier.size(88.dp)) {
                Icon(Icons.Filled.SkipPrevious, "Précédent", modifier = Modifier.size(36.dp))
            }
            Button(onClick = onPlayPause, modifier = Modifier.size(104.dp)) {
                Icon(
                    if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    "Lecture ou pause",
                    modifier = Modifier.size(44.dp),
                )
            }
            Button(onClick = onNext, modifier = Modifier.size(88.dp)) {
                Icon(Icons.Filled.SkipNext, "Suivant", modifier = Modifier.size(36.dp))
            }
        }
        Spacer(modifier = Modifier.size(24.dp))
        Button(onClick = onToggleCarMode, modifier = Modifier.fillMaxWidth()) {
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
        Button(onClick = { onSetMinutes((minutes - 1).coerceAtLeast(0)) }) {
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
