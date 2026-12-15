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

    private val _queue = MutableStateFlow<List<Track>>(emptyList())
    val queue: StateFlow<List<Track>> = _queue.asStateFlow()

    private val _voiceListening = MutableStateFlow(false)
    val voiceListening: StateFlow<Boolean> = _voiceListening.asStateFlow()

    private val likesPrefs = application.getSharedPreferences("voxapp_likes", Context.MODE_PRIVATE)

    fun loadTracks(contentResolver: ContentResolver) {
        val loaded = mediaRepository.loadTracks(contentResolver)
        _tracks.value = loaded
        if (_currentTrack.value == null && loaded.isNotEmpty()) {
            mediaRepository.play(loaded.first(), false)
            _currentTrack.value = loaded.first()
            _isPlaying.value = false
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

    fun play(track: Track, queue: List<Track> = emptyList<Track>()) {
        mediaRepository.play(track)
        _currentTrack.value = track
        _isPlaying.value = true
        if (queue.isNotEmpty()) {
            _queue.value = queue
        }
    }

    fun getQueue(): List<Track> = _queue.value

    fun setVoiceListening(enabled: Boolean) {
        _voiceListening.value = enabled
    }

    fun getDurationMs(): Long = mediaRepository.getDurationMs()

    fun getPositionMs(): Long = mediaRepository.getPositionMs()

    fun seekToPosition(positionMs: Long) {
        mediaRepository.seekToPosition(positionMs)
    }

    fun cycleSpeed() {
        val speeds = floatArrayOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
        val currentIndex = speeds.indices.firstOrNull { speeds[it] == _speed.value }?.coerceAtLeast(0) ?: 0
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
    }

    fun getFavorites(): List<Track> = _tracks.value.filter { _likedTrackIds.value.contains(it.id) }

    companion object {
        private const val LIKES_KEY = "voxapp_liked_track_ids"
    }
}
