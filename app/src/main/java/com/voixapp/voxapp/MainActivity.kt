package com.voixapp.voxapp

import android.media.audiofx.Equalizer
import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.delay
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search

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
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        playerViewModel.stop()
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
                playerViewModel.currentTrack.value?.let { playerViewModel.play(it) }
            }
            VoiceCommandManager.VoiceCommand.PAUSE -> playerViewModel.pause()
            VoiceCommandManager.VoiceCommand.STOP -> playerViewModel.stop()
            VoiceCommandManager.VoiceCommand.NEXT -> playerViewModel.next()
            VoiceCommandManager.VoiceCommand.PREVIOUS -> playerViewModel.previous()
        }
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

    MaterialTheme(
        colorScheme = if (darkTheme) darkColorScheme(
            background = Color(0xFF12121A),
            surface = Color(0xFF1E1E2E),
            surfaceVariant = Color(0xFF2A2A40),
            primary = Color(0xFF7C3AED),
            secondary = Color(0xFF06B6D4),
            onBackground = Color(0xFFFFFFFF),
            onSurface = Color(0xFFFFFFFF),
            onSurfaceVariant = Color(0xFFE6E6FA),
            onPrimary = Color(0xFFFFFFFF),
        ) else lightColorScheme(),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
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
    val tracks by playerViewModel.tracks.collectAsState()
    val currentTrack by playerViewModel.currentTrack.collectAsState()
    val isPlaying by playerViewModel.isPlaying.collectAsState()
    val speed by playerViewModel.speed.collectAsState()
    val likedTrackIds by playerViewModel.likedTrackIds.collectAsState()

    var selectedTab by remember { mutableStateOf(LibraryTab.Library) }
    var searchQuery by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var createdAlbums by remember { mutableStateOf<List<String>>(emptyList()) }
    var createdPlaylists by remember { mutableStateOf<List<List<Track>>>(emptyList()) }
    var expandedMenuTrackId by remember { mutableStateOf<Long?>(null) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedTrackIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var selectionMenuExpanded by remember { mutableStateOf(false) }

    BackHandler(enabled = searchOpen) { searchOpen = false }
    BackHandler(enabled = selectedTab != LibraryTab.Library) { selectedTab = LibraryTab.Library }
    BackHandler(enabled = isSelectionMode) { isSelectionMode = false; selectedTrackIds = emptySet() }

    Scaffold(
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenFullPlayer() }
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = currentTrack?.title ?: "",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { playerViewModel.playPause() }) {
                    Text(if (isPlaying) "Pause" else "Lecture", color = Color.White)
                }
                TextButton(onClick = { playerViewModel.next() }) {
                    Text("Suivant", color = Color.White)
                }
                TextButton(onClick = { playerViewModel.previous() }) {
                    Text("Precedent", color = Color.White)
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(bottom = padding.calculateBottomPadding()),
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onMenuToggle) {
                Icon(imageVector = Icons.Filled.MoreVert, contentDescription = "Menu", tint = Color.White)
            }
            Spacer(modifier = Modifier.weight(1f))
            if (searchOpen) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("Recherche") },
                )
            }
            IconButton(onClick = { searchOpen = !searchOpen }) {
                Icon(imageVector = Icons.Filled.Search, contentDescription = "Recherche", tint = Color.White)
            }
            if (isSelectionMode) {
                Text(text = "${selectedTrackIds.size} selectionne(s)", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                IconButton(onClick = { selectionMenuExpanded = true }) {
                    Icon(imageVector = Icons.Filled.MoreVert, contentDescription = "Selection", tint = Color.White)
                }
            }
        }

        if (isSelectionMode) {
            DropdownMenu(expanded = selectionMenuExpanded, onDismissRequest = { selectionMenuExpanded = false }) {
                DropdownMenuItem(onClick = {
                    val selectedTracks = playerViewModel.tracks.value.filter { selectedTrackIds.contains(it.id) }
                    if (selectedTracks.isNotEmpty()) playerViewModel.play(selectedTracks.first(), selectedTracks)
                }, text = { Text("Lire") })
                DropdownMenuItem(onClick = { currentTrack?.let { createdPlaylists = createdPlaylists + listOf(listOf(it)) } }, text = { Text("Ajouter a la Playlist") })
                DropdownMenuItem(onClick = { }, text = { Text("Ajouter a l'Album") })
                DropdownMenuItem(onClick = { }, text = { Text("Supprimer") })
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            listOf(
                LibraryTab.Library to "Bibliotheque",
                LibraryTab.Albums to "Albums",
                LibraryTab.Folders to "Dossiers",
                LibraryTab.Playlists to "Playlists",
            ).forEach { (tab, label) ->
                Text(
                    text = label,
                    color = Color.White,
                    fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    softWrap = false,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clickable { selectedTab = tab }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        MicIndicator(
            voiceListening = voiceListening,
            lastHeardUtterance = lastHeardUtterance,
            onMicClick = onMicClick,
        )

        when (selectedTab) {
            LibraryTab.Library -> {
                Row(horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        playerViewModel.setShuffle(true)
                        val allTracks = playerViewModel.tracks.value
                        if (allTracks.isNotEmpty()) playerViewModel.play(allTracks.first(), allTracks)
                    }) {
                        Icon(imageVector = Icons.Filled.Shuffle, contentDescription = "Lecture aleatoire", tint = Color.White)
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Lecture aleatoire", color = Color.White)
                    }
                }
                if (!musicPermissionGranted) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "Autorisez l\u00e8cess à vos musiques pour écouter vos fichiers.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White,
                        )
                        Spacer(modifier = Modifier.size(16.dp))
                        Button(onClick = onRequestMusicPermission) {
                            Text("Autoriser l\u00e8cess aux musiques")
                        }
                    }
                } else {
                val visibleTracks = playerViewModel.searchTracks(searchQuery)
                if (visibleTracks.isEmpty()) {
                    Text(
                        text = "Aucune musique trouvée.",
                        modifier = Modifier.padding(24.dp),
                        color = Color.White,
                    )
                } else {
                    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        items(visibleTracks, key = { it.id }) { track ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                TrackListItem(
                                    track = track,
                                    isCurrent = track.id == currentTrack?.id,
                                    isLiked = likedTrackIds.contains(track.id),
                                    onClick = { if (isSelectionMode) { if (selectedTrackIds.contains(track.id)) selectedTrackIds = selectedTrackIds - setOf(track.id) else selectedTrackIds = selectedTrackIds + setOf(track.id) } else { playerViewModel.play(track, visibleTracks) } },
                                    onLike = { playerViewModel.toggleLike(track.id) },
                                    onLongPress = { isSelectionMode = true; selectedTrackIds = selectedTrackIds + setOf(track.id) },
                                )
                                IconButton(onClick = { expandedMenuTrackId = track.id }) {
                                    Icon(imageVector = Icons.Filled.MoreVert, contentDescription = "Actions", tint = Color.White)
                                }
                                if (expandedMenuTrackId == track.id) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        TextButton(onClick = { playerViewModel.play(track, visibleTracks) }) { Text("Lire ensuite", color = Color.White) }
                                        TextButton(onClick = { playerViewModel.play(track, listOf(track) + playerViewModel.getQueue().filter { it.id != track.id }) }) { Text("Ajouter a la file d'attente", color = Color.White) }
                                        TextButton(onClick = { currentTrack?.let { createdPlaylists = createdPlaylists + listOf(listOf(it)) } }) { Text("Ajouter a une Playlist", color = Color.White) }
                                        TextButton(onClick = { }) { Text("Etiquette", color = Color.White) }
                                        TextButton(onClick = { }) { Text("Supprimer", color = Color.White) }
                                    }
                                }
                            }
                        }
                    }
                }
                }
            }
            LibraryTab.Albums -> {
                val groupedAlbums = tracks.groupBy { it.album }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp),
                ) {
                    val albums = (createdAlbums + groupedAlbums.keys.toList()).distinct().sortedBy { it }
                    Button(onClick = { createdAlbums = createdAlbums + listOf("Album ${albums.size + 1}") }) {
                        Text("+ Creer un album")
                    }
                    albums.forEach { album ->
                        val albumTracks = tracks.filter { it.album == album }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { albumTracks.firstOrNull()?.let { playerViewModel.play(it, albumTracks.toList()) } }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = album,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                modifier = Modifier.weight(1f),
                            )
                            Text(text = "${albumTracks.size} titre(s)", color = Color(0xFFB0B0C0))
                        }
                    }
                }
            }
            LibraryTab.Folders -> {
                val groupedFolders = tracks.groupBy { folderOf(it.uri) }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp),
                ) {
                    groupedFolders.entries.sortedBy { it.key }.forEach { (folder, folderTracks) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { folderTracks.firstOrNull()?.let { playerViewModel.play(it, folderTracks.toList()) } }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = folder,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(text = "${folderTracks.size} fichier(s)")
                        }
                    }
                }
            }
            LibraryTab.Playlists -> {
                val favorites = playerViewModel.getFavorites()
                if (favorites.isEmpty()) {
                    Text(text = "Aucune playliste pour le moment.", modifier = Modifier.padding(24.dp), color = Color(0xFFB0B0C0))
                } else {
                    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        items(favorites, key = { it.id }) { track ->
                            TrackListItem(
                                track = track,
                                isCurrent = track.id == currentTrack?.id,
                                isLiked = true,
                                onClick = { if (isSelectionMode) { if (selectedTrackIds.contains(track.id)) selectedTrackIds = selectedTrackIds - setOf(track.id) else selectedTrackIds = selectedTrackIds + setOf(track.id) } else { playerViewModel.play(track, favorites) } },
                                onLike = { playerViewModel.toggleLike(track.id) },
                                onLongPress = { isSelectionMode = true; selectedTrackIds = selectedTrackIds + setOf(track.id) },
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.size(8.dp))
                Button(onClick = {
                    val playlist = currentTrack?.let { listOf(it) } ?: emptyList()
                    createdPlaylists = createdPlaylists + listOf(playlist)
                }) {
                    Text("+ Nouvelle playlist")
                }
            }
        }
        }
    }
}

@Composable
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
    var positionMs by remember { mutableStateOf(0L) }
    var showQueue by remember { mutableStateOf(false) }
    var shuffleEnabled by remember { mutableStateOf(false) }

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
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        if (currentTrack == null) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(text = "Aucune musique trouv\u00e9e.", style = MaterialTheme.typography.bodyLarge, color = Color.White)
                Spacer(modifier = Modifier.size(16.dp))
                TextButton(onClick = onClose) { Text("Fermer") }
            }
        } else if (showQueue && queue.isNotEmpty()) {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                items(queue, key = { it.id }) { track ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { playerViewModel.play(track, queue) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = track.title, style = MaterialTheme.typography.bodyLarge, color = Color.White)
                            Text(text = track.artist, style = MaterialTheme.typography.bodyMedium, color = Color.White)
                        }
                        if (track.id == currentTrack?.id) {
                            Text(text = "En cours", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val context = LocalContext.current
                AsyncImage(
                    model = ImageRequest.Builder(context).data(currentTrack?.uri).build(),
                    contentDescription = currentTrack?.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(280.dp).clip(RoundedCornerShape(16.dp)),
                )
                Spacer(modifier = Modifier.size(16.dp))
                Box(
                    modifier = Modifier
                        .size(280.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF4A1FA2), Color(0xFF12121A)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "🎵", fontSize = 64.sp, color = Color(0xFFB388FF))
                }
                Spacer(modifier = Modifier.size(16.dp))
                Text(text = currentTrack?.title ?: "", style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text(text = currentTrack?.artist ?: "", style = MaterialTheme.typography.bodyLarge, color = Color.White)
                Spacer(modifier = Modifier.size(16.dp))
                Slider(
                    value = progress,
                    onValueChange = { fraction ->
                        if (durationMs > 0) {
                            playerViewModel.seekToPosition((fraction * durationMs).toLong())
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.size(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { playerViewModel.previous() }) { Text("Precedent", color = Color.White) }
                    TextButton(onClick = { playerViewModel.playPause() }) { Text(if (isPlaying) "Pause" else "Lecture", color = Color.White) }
                    TextButton(onClick = { playerViewModel.next() }) { Text("Suivant", color = Color.White) }
                }
                Spacer(modifier = Modifier.size(16.dp))
                MicIndicator(
                    voiceListening = voiceListening,
                    lastHeardUtterance = lastHeardUtterance,
                    onMicClick = onMicClick,
                )
                Spacer(modifier = Modifier.size(24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showQueue = !showQueue }) { Icon(imageVector = Icons.Filled.List, contentDescription = "File d'attente", tint = Color.White) }
                    IconButton(onClick = { currentTrack?.let { playerViewModel.toggleLike(it.id) } }) { Icon(imageVector = Icons.Filled.ThumbUp, contentDescription = "Ajouter aux Favoris", tint = Color.White) }
                    IconButton(onClick = { shuffleEnabled = !shuffleEnabled; playerViewModel.setShuffle(shuffleEnabled) }) {
                        Icon(imageVector = Icons.Filled.Shuffle, contentDescription = "Lecture aleatoire", tint = if (shuffleEnabled) Color(0xFF00E674) else Color.White)
                    }
                    TextButton(onClick = { playerViewModel.cycleSpeed() }) { Text(text = "Vitesse ${speed}x", color = Color.White) }
                }
            }
        }

        TextButton(modifier = Modifier.align(Alignment.TopEnd), onClick = onClose) { Text("Fermer") }
    }
}

private fun folderOf(uri: String): String = uri.substringBeforeLast('/', uri)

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
    val micColor = if (voiceListening) Color(0xFF00E676) else Color(0xFFFF5252)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onMicClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "🎤",
            fontSize = 24.sp,
            color = micColor.copy(alpha = micAlpha),
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(
            text = if (voiceListening) "Micro: FR/EN (Actif)" else "Micro: FR/EN",
            color = Color.White,
            fontSize = 14.sp,
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(
            text = "Dernier: ${if (lastHeardUtterance.isBlank()) "rien" else lastHeardUtterance}",
            color = Color(0xFFB0B0C0),
            fontSize = 12.sp,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackListItem(
    track: Track,
    isCurrent: Boolean,
    isLiked: Boolean,
    onClick: () -> Unit,
    onLike: () -> Unit,
    onLongPress: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongPress)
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
            Text(text = track.title, style = MaterialTheme.typography.bodyLarge, color = Color.White)
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        TextButton(onClick = onLike) {
            Text(text = if (isLiked) "Likes" else "Like")
        }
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
