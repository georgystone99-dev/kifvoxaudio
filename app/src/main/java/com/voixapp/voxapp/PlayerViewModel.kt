package com.voixapp.voxapp

import android.app.Application
import android.content.ContentResolver
import android.content.Context
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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

    private val likesPrefs = application.getSharedPreferences("voxapp_likes", Context.MODE_PRIVATE)

    fun loadTracks(contentResolver: ContentResolver) {
        val loaded = mediaRepository.loadTracks(contentResolver)
        _tracks.value = loaded
        if (_currentTrack.value == null && loaded.isNotEmpty()) {
            mediaRepository.play(loaded.first())
            _currentTrack.value = loaded.first()
            _isPlaying.value = true
        }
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

    fun play(track: Track) {
        mediaRepository.play(track)
        _currentTrack.value = track
        _isPlaying.value = true
    }

    fun playPause() {
        if (_isPlaying.value) {
            pause()
        } else {
            _currentTrack.value?.let { mediaRepository.play(it) }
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

    fun getFavorites(): List<Track> = _tracks.value.filter { _likedTrackIds.value.contains(it.id) }

    companion object {
        private const val LIKES_KEY = "voxapp_liked_track_ids"
    }
}
