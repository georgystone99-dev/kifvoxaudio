package com.voixapp.voxapp

import android.content.Context
import android.content.Intent
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

object PlaybackEngine {
    @Volatile
    private var sharedPlayer: ExoPlayer? = null

    fun player(context: Context): ExoPlayer = sharedPlayer ?: synchronized(this) {
        sharedPlayer ?: ExoPlayer.Builder(context.applicationContext).build().also { sharedPlayer = it }
    }

    fun release() {
        synchronized(this) {
            sharedPlayer?.release()
            sharedPlayer = null
        }
    }
}

@UnstableApi
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        mediaSession = MediaSession.Builder(this, PlaybackEngine.player(this)).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player?.playWhenReady != true) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        PlaybackEngine.release()
        super.onDestroy()
    }
}
