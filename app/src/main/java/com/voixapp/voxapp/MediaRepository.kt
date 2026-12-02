package com.voixapp.voxapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer

class MediaRepository(context: Context) {

    private val exoPlayer: ExoPlayer = ExoPlayer.Builder(context).build()
    private val metadataRetriever = MediaMetadataRetriever()

    private val tracks = mutableListOf<Track>()
    private var currentIndex = 0
    private var playing = false
    private var duckingEnabled = false

    init {
        val musicDir = context.filesDir
        tracks.addAll(
            listOf(
                Track(1, "Neon Skyline", "Midnight Drive", "Neon Skyline", musicDir.absolutePath + "/neon_skyline.mp3"),
                Track(2, "Ocean Eyes", "Coastal", "Ocean Eyes", musicDir.absolutePath + "/ocean_eyes.mp3"),
                Track(3, "Golden Hour", "Aurora", "Golden Hour", musicDir.absolutePath + "/golden_hour.mp3"),
                Track(4, "Night Call", "Urban Lights", "Night Call", musicDir.absolutePath + "/night_call.mp3"),
                Track(5, "Skyline Dreams", "Midnight Drive", "Skyline Dreams", musicDir.absolutePath + "/skyline_dreams.mp3"),
            ),
        )
    }

    fun setTracks(tracks: List<Track>) {
        this.tracks.clear()
        this.tracks.addAll(tracks)
        currentIndex = 0
    }

    fun getTracks(): List<Track> = tracks.toList()

    fun getCurrentTrack(): Track? = tracks.getOrNull(currentIndex)

    fun play(track: Track) {
        val index = tracks.indexOf(track).takeIf { it >= 0 } ?: 0
        currentIndex = index
        exoPlayer.setMediaItem(MediaItem.fromUri(track.uri), true)
        exoPlayer.prepare()
        exoPlayer.play()
        playing = true
    }

    fun playCurrentTrack() {
        val track = tracks.getOrNull(currentIndex) ?: return
        play(track)
    }

    fun togglePlayPause() {
        if (playing) {
            exoPlayer.pause()
            playing = false
        } else {
            playCurrentTrack()
        }
    }

    fun pause() {
        exoPlayer.pause()
        playing = false
    }

    fun stop() {
        exoPlayer.stop()
        playing = false
    }

    fun next() {
        if (tracks.isEmpty()) return
        currentIndex = ((currentIndex + 1) % tracks.size).also { play(tracks[it]) }
    }

    fun previous() {
        if (tracks.isEmpty()) return
        if (currentIndex > 0) currentIndex = currentIndex - 1
        play(tracks[currentIndex])
    }

    fun isPlaying(): Boolean = playing

    fun setDuckingEnabled(enabled: Boolean) {
        duckingEnabled = enabled
        exoPlayer.volume = if (enabled) DUCK_VOLUME else BASE_VOLUME
    }

    val audioSessionId: Int
        get() = exoPlayer.audioSessionId

    fun getCover(track: Track): Bitmap? = try {
        metadataRetriever.setDataSource(track.uri)
        val art = metadataRetriever.getEmbeddedPicture() ?: return null
        BitmapFactory.decodeByteArray(art, 0, art.size)
    } catch (e: Exception) {
        null
    } finally {
        try {
            metadataRetriever.release()
        } catch (e: Exception) {
        }
    }

    fun release() {
        exoPlayer.release()
        try {
            metadataRetriever.release()
        } catch (e: Exception) {
        }
    }

    companion object {
        const val BASE_VOLUME = 1f
        const val DUCK_VOLUME = 0.3f
    }
}
