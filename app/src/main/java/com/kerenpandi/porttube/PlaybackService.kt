package com.kerenpandi.porttube

import android.content.Intent
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * MediaSessionService supplies Android's native media notification and controls
 * for Quick Settings, the notification shade, and the lock screen.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {

    override fun onCreate() {
        super.onCreate()
        // PlayerHolder owns the single ExoPlayer and MediaSession instance.
        PlayerHolder.get(this)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        PlayerHolder.session()

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = PlayerHolder.current()
        if (player == null || !player.playWhenReady ||
            player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED
        ) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        // Player/session lifetime is managed by PlayerHolder.
        super.onDestroy()
    }

    companion object {
        fun start(context: android.content.Context, title: String) {
            context.startForegroundService(Intent(context, PlaybackService::class.java))
        }

        fun stop(context: android.content.Context) {
            context.stopService(Intent(context, PlaybackService::class.java))
        }
    }
}
