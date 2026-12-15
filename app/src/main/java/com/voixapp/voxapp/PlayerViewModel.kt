package com.voixapp.voxapp

import android.app.Application
import android.content.ContentResolver
import android.content.Context
import androidx.media3.common.Player
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

data class UserPlaylist(val name: String, val trackIds: List<Long>)

class PlayerViewModel(
    application: Application,
    private val mediaRepository: MediaRepository,
) : ViewModel() {

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _currentTrack = MutableStateFlow<Track?>(null)
    val currentTrack: StateFlow<Track?> = _currentTrack.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _speed = MutableStateFlow(1f)
    val speed: StateFlow<Float> = _speed.asStateFlow()

    private val _likedTrackIds = MutableStateFlow<Set<Long>>(emptySet())
    val likedTrackIds: StateFlow<Set<Long>> = _likedTrackIds.asStateFlow()

    private val _queue = MutableStateFlow<List<Track>>(emptyList())
    val queue: StateFlow<List<Track>> = _queue.asStateFlow()

    private val _playlists = MutableStateFlow<List<UserPlaylist>>(emptyList())
    val playlists: StateFlow<List<UserPlaylist>> = _playlists.asStateFlow()

    private val _shuffleEnabled = MutableStateFlow(false)
    val shuffleEnabled: StateFlow<Boolean> = _shuffleEnabled.asStateFlow()

    private val _voiceListening = MutableStateFlow(false)
    val voiceListening: StateFlow<Boolean> = _voiceListening.asStateFlow()

    private val likesPrefs = application.getSharedPreferences("voxapp_likes", Context.MODE_PRIVATE)
    private val libraryPrefs = application.getSharedPreferences("voxapp_library", Context.MODE_PRIVATE)
    private val playlistPrefs = application.getSharedPreferences("voxapp_playlists", Context.MODE_PRIVATE)
    private var sleepTimer: Job? = null
    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            _currentTrack.value = mediaRepository.getCurrentTrack()
            _queue.value = mediaRepository.getPlaybackQueue()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isPlaying.value = isPlaying
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            _queue.value = mediaRepository.getPlaybackQueue()
        }
    }

    init {
        _speed.value = mediaRepository.getPlaybackSpeed()
        _shuffleEnabled.value = mediaRepository.getShuffleEnabled()
        _likedTrackIds.value = likesPrefs.getStringSet(LIKES_KEY, emptySet())
            .orEmpty()
            .mapNotNull(String::toLongOrNull)
            .toSet()
        loadPlaylists()
        mediaRepository.addPlayerListener(playerListener)
    }

    fun loadTracks(contentResolver: ContentResolver) {
        val loaded = mediaRepository.loadTracks(contentResolver)
            .filterNot { hiddenTrackIds().contains(it.id) }
            .map { track ->
                track.copy(
                    title = libraryPrefs.getString("title:${track.uri}", track.title) ?: track.title,
                    artist = libraryPrefs.getString("artist:${track.uri}", track.artist) ?: track.artist,
                )
            }
        mediaRepository.setTracks(loaded)
        _tracks.value = loaded
        val existingCurrent = mediaRepository.getCurrentTrack()?.let { current ->
            loaded.firstOrNull { it.id == current.id }
        }
        if (existingCurrent != null) {
            _currentTrack.value = existingCurrent
            _isPlaying.value = mediaRepository.isPlaying()
        } else if (loaded.isNotEmpty()) {
            mediaRepository.play(loaded.first(), autoPlay = false)
            _currentTrack.value = loaded.first()
            _isPlaying.value = false
        }
        _queue.value = mediaRepository.getPlaybackQueue()
    }

    fun searchTracks(query: String): List<Track> {
        val q = query.trim().lowercase()
        val tracks = _tracks.value
        if (q.isEmpty()) {
            return tracks
        }
        return tracks.filter { track ->
            track.title.lowercase().contains(q) ||
                track.artist.lowercase().contains(q) ||
                track.album.lowercase().contains(q)
        }
    }

    fun play(track: Track, queue: List<Track> = emptyList<Track>()) {
        mediaRepository.play(track, queue)
        _currentTrack.value = track
        _isPlaying.value = true
        _queue.value = mediaRepository.getPlaybackQueue()
    }

    fun getQueue(): List<Track> = _queue.value

    fun playNext(track: Track) {
        mediaRepository.enqueueNext(track)
        _queue.value = mediaRepository.getPlaybackQueue()
    }

    fun addToQueue(track: Track) {
        mediaRepository.enqueue(track)
        _queue.value = mediaRepository.getPlaybackQueue()
    }

    fun removeFromQueue(index: Int) {
        mediaRepository.removeQueueItem(index)
        _queue.value = mediaRepository.getPlaybackQueue()
        mediaRepository.getCurrentTrack()?.let { _currentTrack.value = it }
    }

    fun removeTrack(track: Track) {
        _queue.value.indices.filter { _queue.value[it].id == track.id }.asReversed()
            .forEach(mediaRepository::removeQueueItem)
        libraryPrefs.edit().putStringSet(
            HIDDEN_TRACKS_KEY,
            hiddenTrackIds().plus(track.id).map(Long::toString).toSet(),
        ).apply()
        val remaining = _tracks.value.filterNot { it.id == track.id }
        _tracks.value = remaining
        mediaRepository.setTracks(remaining)
        _likedTrackIds.value = _likedTrackIds.value - track.id
        likesPrefs.edit().putStringSet(LIKES_KEY, _likedTrackIds.value.map(Long::toString).toSet()).apply()
        _playlists.value = _playlists.value.map { playlist ->
            playlist.copy(trackIds = playlist.trackIds - track.id)
        }
        savePlaylists()
        _queue.value = _queue.value.filterNot { it.id == track.id }
    }

    fun saveTrackDetails(track: Track, title: String, artist: String) {
        libraryPrefs.edit()
            .putString("title:${track.uri}", title)
            .putString("artist:${track.uri}", artist)
            .apply()
        val updated = track.copy(title = title, artist = artist)
        _tracks.value = _tracks.value.map { if (it.id == track.id) updated else it }
        if (_currentTrack.value?.id == track.id) _currentTrack.value = updated
        mediaRepository.setTracks(_tracks.value)
        _queue.value = _queue.value.mapNotNull { queued -> _tracks.value.firstOrNull { it.id == queued.id } }
    }

    fun createPlaylist(name: String): Boolean {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || cleanName.equals(FAVORITES, ignoreCase = true) ||
            _playlists.value.any { it.name.equals(cleanName, ignoreCase = true) }
        ) return false
        _playlists.value = _playlists.value + UserPlaylist(cleanName, emptyList())
        savePlaylists()
        return true
    }

    fun addToPlaylist(name: String, track: Track) {
        if (name == FAVORITES) {
            if (!_likedTrackIds.value.contains(track.id)) toggleLike(track.id)
            return
        }
        _playlists.value = _playlists.value.map { playlist ->
            if (playlist.name == name && track.id !in playlist.trackIds) {
                playlist.copy(trackIds = playlist.trackIds + track.id)
            } else playlist
        }
        savePlaylists()
    }

    fun removeFromPlaylist(name: String, track: Track) {
        if (name == FAVORITES) {
            if (_likedTrackIds.value.contains(track.id)) toggleLike(track.id)
            return
        }
        _playlists.value = _playlists.value.map { playlist ->
            if (playlist.name == name) playlist.copy(trackIds = playlist.trackIds - track.id) else playlist
        }
        savePlaylists()
    }

    fun getPlaylistTracks(playlist: UserPlaylist): List<Track> =
        playlist.trackIds.mapNotNull { id -> _tracks.value.firstOrNull { it.id == id } }

    fun setSleepTimer(minutes: Int) {
        sleepTimer?.cancel()
        if (minutes > 0) {
            sleepTimer = viewModelScope.launch {
                delay(minutes * 60_000L)
                pause()
            }
        }
    }

    fun setVoiceListening(enabled: Boolean) {
        _voiceListening.value = enabled
    }

    fun getDurationMs(): Long = mediaRepository.getDurationMs()

    fun getPositionMs(): Long = mediaRepository.getPositionMs()

    fun seekToPosition(positionMs: Long) {
        mediaRepository.seekToPosition(positionMs)
    }

    fun cycleSpeed() {
        val speeds = floatArrayOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val currentIndex = speeds.indices.firstOrNull { speeds[it] == _speed.value } ?: 1
        val nextSpeed = speeds[(currentIndex + 1) % speeds.size]
        setSpeed(nextSpeed)
    }

    fun playPause() {
        if (_isPlaying.value) {
            pause()
        } else {
            resume()
        }
    }

    fun resume() {
        if (_currentTrack.value != null) {
            mediaRepository.resume()
            _isPlaying.value = true
        }
    }

    fun pause() {
        mediaRepository.pause()
        _isPlaying.value = false
    }

    fun stop() {
        mediaRepository.stop()
        _isPlaying.value = false
    }

    fun next() {
        mediaRepository.next()
        _currentTrack.value = mediaRepository.getCurrentTrack()
    }

    fun previous() {
        mediaRepository.previous()
        _currentTrack.value = mediaRepository.getCurrentTrack()
    }

    fun setSpeed(value: Float) {
        mediaRepository.setPlaybackSpeed(value)
        _speed.value = value
    }

    fun toggleLike(trackId: Long) {
        val liked = _likedTrackIds.value.toMutableSet()
        if (liked.contains(trackId)) {
            liked.remove(trackId)
        } else {
            liked.add(trackId)
        }
        _likedTrackIds.value = liked
        likesPrefs.edit().putStringSet("voxapp_liked_track_ids", liked.map { it.toString() }.toSet()).apply()
    }

    fun setShuffle(enabled: Boolean) {
        mediaRepository.setShuffle(enabled)
        _shuffleEnabled.value = enabled
    }

    fun getFavorites(): List<Track> = _tracks.value.filter { _likedTrackIds.value.contains(it.id) }

    override fun onCleared() {
        sleepTimer?.cancel()
        mediaRepository.removePlayerListener(playerListener)
        super.onCleared()
    }

    companion object {
        private const val LIKES_KEY = "voxapp_liked_track_ids"
        private const val HIDDEN_TRACKS_KEY = "voxapp_hidden_track_ids"
        private const val PLAYLIST_NAMES_KEY = "playlist_names"
        const val FAVORITES = "Favoris"
    }

    private fun hiddenTrackIds(): Set<Long> =
        libraryPrefs.getStringSet(HIDDEN_TRACKS_KEY, emptySet()).orEmpty().mapNotNull(String::toLongOrNull).toSet()

    private fun loadPlaylists() {
        val names = JSONArray(playlistPrefs.getString(PLAYLIST_NAMES_KEY, "[]"))
        _playlists.value = List(names.length()) { index ->
            names.optString(index)
        }.filter(String::isNotBlank).map { name ->
            UserPlaylist(
                name,
                playlistPrefs.getStringSet("tracks:$name", emptySet())
                    .orEmpty()
                    .mapNotNull(String::toLongOrNull),
            )
        }
    }

    private fun savePlaylists() {
        val names = JSONArray()
        _playlists.value.forEach { playlist ->
            names.put(playlist.name)
            playlistPrefs.edit()
                .putStringSet("tracks:${playlist.name}", playlist.trackIds.map(Long::toString).toSet())
                .apply()
        }
        playlistPrefs.edit().putString(PLAYLIST_NAMES_KEY, names.toString()).apply()
    }

}
