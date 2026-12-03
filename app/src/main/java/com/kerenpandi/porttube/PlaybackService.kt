package com.kerenpandi.porttube

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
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
        // WAJIB: masuk foreground segera, kalau tidak -> crash
        // ForegroundServiceDidNotStartInTimeException
        startForegroundNow()
    }

    private fun startForegroundNow() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(LEGACY_CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        LEGACY_CHANNEL_ID,
                        "PortTube",
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
        }
        val notification = NotificationCompat.Builder(this, LEGACY_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("PortTube")
            .setContentText("Memutar video")
            .setOngoing(true)
            .setSilent(true)
            .build()

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, notification)
        }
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
        const val NOTIF_ID = 2001
        const val LEGACY_CHANNEL_ID = "playback_legacy"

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
