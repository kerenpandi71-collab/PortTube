package com.kerenpandi.porttube

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/** Periodically checks public channel feeds and notifies about newly published videos. */
class SubscriptionNotificationWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {

    override fun doWork(): Result {
        if (Build.VERSION.SDK_INT >= 33 &&
            applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val channels = SubscriptionStore.getAll(applicationContext)
        if (channels.isEmpty()) return Result.success()

        val prefs = applicationContext.getSharedPreferences("porttube_subscription_notifications", Context.MODE_PRIVATE)
        for (channelUrl in channels) {
            try {
                val feed = ServiceList.YouTube.getFeedExtractor(channelUrl) ?: continue
                feed.fetchPage()
                val latest = feed.initialPage.items.filterIsInstance<StreamInfoItem>().firstOrNull() ?: continue
                val key = "latest_" + channelUrl.hashCode()
                val previousUrl = prefs.getString(key, null)
                prefs.edit().putString(key, latest.url).apply()
                if (previousUrl != null && previousUrl != latest.url) {
                    showNotification(channelUrl, latest)
                }
            } catch (e: Exception) {
                AppErrorLog.record(applicationContext, "Notifikasi langganan", e.message ?: e.toString(), e)
            }
        }
        return Result.success()
    }

    private fun showNotification(channelUrl: String, item: StreamInfoItem) {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Video channel langganan", NotificationManager.IMPORTANCE_DEFAULT)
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
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_porttube)
            .setContentTitle(item.name)
            .setContentText("Video baru dari channel langganan PortTube")
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.name + "\n" + channelUrl))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(item.url.hashCode(), notification)
    }

    companion object { private const val CHANNEL_ID = "porttube_subscriptions" }
}
