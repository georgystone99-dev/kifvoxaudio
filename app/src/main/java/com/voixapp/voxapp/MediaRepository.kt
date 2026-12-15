package com.voixapp.voxapp

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder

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

    fun loadTracks(contentResolver: ContentResolver): List<Track> {
        val tracks = mutableListOf<Track>()
        val collection = MediaStore.Audio.Media.getContentUri("external")
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DATA,
        )
        val selection = MediaStore.Audio.Media.IS_MUSIC + " = 1"
        contentResolver.query(
            collection,
            projection,
            selection,
            null,
            null,
            null,
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val dataColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val title = cursor.getString(titleColumn) ?: "Unknown"
                val artist = cursor.getString(artistColumn) ?: "Unknown"
                val album = cursor.getString(albumColumn) ?: "Unknown"
                val data = cursor.getString(dataColumn) ?: continue
                tracks.add(Track(id, title, artist, album, data))
            }
        }
        setTracks(tracks)
        return tracks.toList()
    }

    fun searchTracks(query: String): List<Track> {
        val q = query.trim().lowercase()
        val allTracks = getTracks()
        if (q.isEmpty()) {
            return allTracks
        }
        return allTracks.filter { track ->
            track.title.lowercase().contains(q) ||
                track.artist.lowercase().contains(q) ||
                track.album.lowercase().contains(q)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        exoPlayer.setPlaybackSpeed(speed)
    }

    fun getCurrentTrack(): Track? = tracks.getOrNull(currentIndex)

    fun play(track: Track, autoPlay: Boolean = true) {
        val index = tracks.indexOf(track).takeIf { it >= 0 } ?: 0
        currentIndex = index
        exoPlayer.setMediaItem(MediaItem.fromUri(track.uri), true)
        exoPlayer.prepare()
        if (autoPlay) {
            exoPlayer.play()
        }
        playing = autoPlay
    }

    fun setShuffle(enabled: Boolean) {
        exoPlayer.setShuffleOrder(
            if (enabled) ShuffleOrder.DefaultShuffleOrder(System.currentTimeMillis().toInt()) else ShuffleOrder.UnshuffledShuffleOrder(0)
        )
    }

    fun playCurrentTrack() {
        val track = tracks.getOrNull(currentIndex) ?: return
        play(track)
    }

    fun resume() {
        exoPlayer.play()
        playing = true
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
        if (exoPlayer.hasPreviousMediaItem()) {
            exoPlayer.seekToPreviousMediaItem()
            currentIndex = exoPlayer.currentMediaItemIndex
        } else if (currentIndex > 0) {
            currentIndex -= 1
            play(tracks[currentIndex])
        }
    }

    fun isPlaying(): Boolean = playing

    fun setDuckingEnabled(enabled: Boolean) {
        duckingEnabled = enabled
        exoPlayer.volume = if (enabled) DUCK_VOLUME else BASE_VOLUME
    }

    val audioSessionId: Int
        get() = exoPlayer.audioSessionId

    fun getDurationMs(): Long = exoPlayer.duration.coerceAtLeast(0L)

    fun getPositionMs(): Long = exoPlayer.currentPosition

    fun seekToPosition(positionMs: Long) {
        exoPlayer.seekTo(0, positionMs)
    }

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
