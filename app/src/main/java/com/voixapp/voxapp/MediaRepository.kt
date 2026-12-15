package com.voixapp.voxapp

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

class MediaRepository(context: Context) {

    private val exoPlayer: ExoPlayer = PlaybackEngine.player(context)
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

    fun getPlaybackSpeed(): Float = exoPlayer.playbackParameters.speed

    fun getCurrentTrack(): Track? {
        val mediaId = exoPlayer.currentMediaItem?.mediaId
        return tracks.firstOrNull { it.id.toString() == mediaId } ?: tracks.getOrNull(currentIndex)
    }

    fun addPlayerListener(listener: Player.Listener) {
        exoPlayer.addListener(listener)
    }

    fun removePlayerListener(listener: Player.Listener) {
        exoPlayer.removeListener(listener)
    }

    fun play(track: Track, queue: List<Track> = emptyList(), autoPlay: Boolean = true) {
        val playbackQueue = if (queue.isEmpty()) {
            listOf(track)
        } else {
            listOf(track) + queue.filterNot { it.id == track.id }
        }
        currentIndex = tracks.indexOf(track).takeIf { it >= 0 } ?: 0
        exoPlayer.setMediaItems(playbackQueue.map(::mediaItem), 0, 0L)
        exoPlayer.prepare()
        if (autoPlay) {
            exoPlayer.play()
        }
        playing = autoPlay
    }

    fun setShuffle(enabled: Boolean) {
        exoPlayer.shuffleModeEnabled = enabled
    }

    fun enqueueNext(track: Track) {
        val insertionIndex = (exoPlayer.currentMediaItemIndex + 1).coerceAtLeast(0)
        exoPlayer.addMediaItem(insertionIndex, mediaItem(track))
    }

    fun enqueue(track: Track) {
        exoPlayer.addMediaItem(mediaItem(track))
    }

    fun removeQueueItem(index: Int) {
        if (index in 0 until exoPlayer.mediaItemCount) exoPlayer.removeMediaItem(index)
    }

    fun getPlaybackQueue(): List<Track> = (0 until exoPlayer.mediaItemCount).mapNotNull { index ->
        val item = exoPlayer.getMediaItemAt(index)
        tracks.firstOrNull { it.id.toString() == item.mediaId }
            ?: item.localConfiguration?.uri?.toString()?.let { uri -> tracks.firstOrNull { it.uri == uri } }
    }

    fun getCurrentQueueIndex(): Int = exoPlayer.currentMediaItemIndex

    fun getShuffleEnabled(): Boolean = exoPlayer.shuffleModeEnabled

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
        if (exoPlayer.hasNextMediaItem()) {
            exoPlayer.seekToNextMediaItem()
            exoPlayer.play()
            exoPlayer.currentMediaItem?.mediaId?.toLongOrNull()?.let { id ->
                currentIndex = tracks.indexOfFirst { it.id == id }.coerceAtLeast(0)
            }
        } else if (tracks.isNotEmpty()) {
            currentIndex = ((currentIndex + 1) % tracks.size)
            play(tracks[currentIndex])
        }
    }

    fun previous() {
        if (tracks.isEmpty()) return
        if (exoPlayer.hasPreviousMediaItem()) {
            exoPlayer.seekToPreviousMediaItem()
            exoPlayer.currentMediaItem?.mediaId?.toLongOrNull()?.let { id ->
                currentIndex = tracks.indexOfFirst { it.id == id }.coerceAtLeast(0)
            }
        } else if (currentIndex > 0) {
            currentIndex -= 1
            play(tracks[currentIndex])
        }
    }

    private fun mediaItem(track: Track): MediaItem = MediaItem.Builder()
        .setMediaId(track.id.toString())
        .setUri(track.uri)
        .build()

    fun isPlaying(): Boolean = exoPlayer.isPlaying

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
