package com.kerenpandi.porttube

import android.content.Context
import android.content.Intent
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * MediaSessionService: notifikasi media otomatis (play/pause/next),
 * kontrol di lockscreen, dan kartu media di panel QS.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {

    override fun onCreate() {
        super.onCreate()
        // pastikan player + MediaSession sudah ada (dibuat sekali di PlayerHolder)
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
        // session dimiliki PlayerHolder, jangan di-release di sini
        super.onDestroy()
    }

    companion object {
        fun start(context: Context, title: String) {
            val intent = Intent(context, PlaybackService::class.java)
            intent.putExtra("title", title)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PlaybackService::class.java))
        }
    }
}
