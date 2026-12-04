package com.kerenpandi.porttube

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.bumptech.glide.Glide
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

/**
 * Cek feed channel langganan secara berkala lalu kirim notifikasi
 * untuk setiap video baru atau live yang baru mulai.
 */
class SubscriptionNotificationWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {

    override fun doWork(): Result {
        if (Build.VERSION.SDK_INT >= 33 &&
            applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val prefs = applicationContext.getSharedPreferences("porttube_subscription_notifications", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("enabled", true)) return Result.success()

        val channels = SubscriptionStore.getAll(applicationContext)
        if (channels.isEmpty()) return Result.success()

        for (channelUrl in channels) {
            try {
                val feed = ServiceList.YouTube.getFeedExtractor(channelUrl) ?: continue
                feed.fetchPage()
                val items = feed.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .take(10)
                if (items.isEmpty()) continue

                val key = "seen_" + channelUrl.hashCode()
                val seen = prefs.getStringSet(key, emptySet())?.toHashSet() ?: HashSet()
                val fresh = items.filter { !seen.contains(it.url) }

                // Umpankan dari yang paling lama ke paling baru supaya notif terakhir = terbaru.
                // Pada pengecekan pertama (baseline kosong) tetap notifkan video/live dari
                // 24 jam terakhir agar notifikasi langsung terasa setelah instalasi.
                val firstCheck = seen.isEmpty()
                for (item in fresh.reversed().takeLast(3)) {
                    if (!firstCheck || isRecent(item)) showNotification(item)
                }

                seen.addAll(items.map { it.url })
                while (seen.size > MAX_SEEN) {
                    seen.remove(seen.first())
                }
                prefs.edit().putStringSet(key, seen).apply()
            } catch (e: Exception) {
                AppErrorLog.record(applicationContext, "Notifikasi langganan", e.message ?: e.toString(), e)
            }
        }
        return Result.success()
    }

    private fun showNotification(item: StreamInfoItem) {
        val isLive = item.streamType == StreamType.LIVE_STREAM
        val channelName = item.uploaderName?.takeIf { it.isNotBlank() } ?: "Channel langganan"

        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = if (isLive) CHANNEL_LIVE else CHANNEL_UPLOADS
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_UPLOADS, "Video baru langganan", NotificationManager.IMPORTANCE_DEFAULT)
            )
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_LIVE, "Live langganan", NotificationManager.IMPORTANCE_HIGH)
            )
        }

        val intent = Intent(applicationContext, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_URL, item.url)
            putExtra(PlayerActivity.EXTRA_TITLE, item.name)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            applicationContext, item.url.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.drawable.ic_stat_porttube)
            .setContentTitle(if (isLive) "\uD83D\uDD34 $channelName sedang LIVE" else "Video baru dari $channelName")
            .setContentText(item.name)
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.name))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(if (isLive) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(if (isLive) NotificationCompat.CATEGORY_EVENT else NotificationCompat.CATEGORY_SOCIAL)
            .setShowWhen(true)

        try {
            item.uploadDate?.offsetDateTime()?.toInstant()?.toEpochMilli()?.let { builder.setWhen(it) }
        } catch (_: Exception) {
        }

        try {
            val thumbUrl = item.thumbnails.maxByOrNull { it.height }?.url
            if (!thumbUrl.isNullOrBlank()) {
                val bitmap = Glide.with(applicationContext)
                    .asBitmap()
                    .load(thumbUrl)
                    .submit(512, 288)
                    .get()
                if (bitmap != null) {
                    builder.setLargeIcon(bitmap)
                    builder.setStyle(
                        NotificationCompat.BigPictureStyle()
                            .bigPicture(bitmap)
                            .bigLargeIcon(null as Bitmap?)
                    )
                }
            }
        } catch (_: Exception) {
        }

        NotificationManagerCompat.from(applicationContext).notify(item.url.hashCode(), builder.build())
    }

    private fun isRecent(item: StreamInfoItem): Boolean {
        if (item.streamType == StreamType.LIVE_STREAM) return true
        return try {
            val millis = item.uploadDate?.offsetDateTime()?.toInstant()?.toEpochMilli() ?: return false
            millis >= System.currentTimeMillis() - RECENT_WINDOW_MS
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        private const val CHANNEL_UPLOADS = "porttube_subscriptions"
        private const val CHANNEL_LIVE = "porttube_live"
        private const val MAX_SEEN = 80
        private const val RECENT_WINDOW_MS = 24L * 60 * 60 * 1000
    }
}
