package com.kerenpandi.porttube

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Environment
import android.os.IBinder
import java.io.File
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import okhttp3.OkHttpClient
import okhttp3.Request

class DownloadService : Service() {

    private val client = OkHttpClient.Builder()
        .connectTimeout(Duration.ofSeconds(20))
        .readTimeout(Duration.ofSeconds(60))
        .build()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: return stop()
        val url = intent.getStringExtra(EXTRA_URL) ?: return stop()
        val key = downloadKey(title, url)
        if (activeDownloads.containsKey(key)) {
            stop()
            return START_NOT_STICKY
        }
        val notificationId = 2000 + (key.hashCode() and 0x7FFFFF)
        activeDownloads[key] = notificationId

        startForegroundSafe(notificationId, buildProgressNotification(title))

        Thread {
            var success = false
            try {
                success = runDownload(url, title, notificationId)
            } catch (e: Exception) {
                AppErrorLog.record(this, "Unduh video", e.message ?: e.toString(), e)
            }
            activeDownloads.remove(key)
            notifyFinished(title, notificationId, success)
            if (activeDownloads.isEmpty()) stopSelf()
        }.start()

        return START_NOT_STICKY
    }

    private fun stop(): Int {
        stopSelf()
        return START_NOT_STICKY
    }

    private fun runDownload(url: String, title: String, notificationId: Int): Boolean {
        val dir = File(
            getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: filesDir,
            "PortTube"
        )
        if (!dir.exists()) dir.mkdirs()
        val safeName = title.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .trim().take(80).ifBlank { "video" }
        var target = File(dir, "$safeName.mp4")
        var suffix = 1
        while (target.exists()) {
            target = File(dir, "${safeName} ($suffix).mp4")
            suffix++
        }
        val partial = File(dir, target.name + ".part")

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Server merespons ${response.code}")
            }
            val body = response.body ?: throw IllegalStateException("Respons kosong")
            val total = body.contentLength()
            var written = 0L
            var lastPercent = -10
            body.byteStream().use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        written += read
                        if (total > 0) {
                            val percent = (written * 100 / total).toInt()
                            if (percent >= lastPercent + 5) {
                                lastPercent = percent
                                updateProgress(title, notificationId, percent, written)
                            }
                        }
                    }
                }
            }
            if (!partial.renameTo(target)) {
                partial.copyTo(target, overwrite = true)
                partial.delete()
            }
            return target.exists() && target.length() > 0L
        }
    }

    private fun updateProgress(title: String, notificationId: Int, percent: Int, written: Long) {
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_porttube)
            .setContentTitle("Mengunduh: $title")
            .setContentText("$percent% (" + formatSize(written) + ")")
            .setProgress(100, percent, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        notifyCompat(notificationId, notification)
    }

    private fun buildProgressNotification(title: String): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_porttube)
            .setContentTitle("Mengunduh: $title")
            .setContentText("Menyiapkan unduhan…")
            .setProgress(100, 0, true)
            .setOngoing(true)
            .build()

    private fun notifyFinished(title: String, notificationId: Int, success: Boolean) {
        val text = if (success) "Selesai — tersimpan di folder PortTube" else "Gagal mengunduh"
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_porttube)
            .setContentTitle(if (success) "Unduhan selesai" else "Unduhan gagal")
            .setContentText("$title — $text")
            .setAutoCancel(true)
            .build()
        notifyCompat(notificationId, notification)
    }

    private fun startForegroundSafe(id: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                id,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(id, notification)
        }
    }

    private fun notifyCompat(id: Int, notification: Notification) {
        getSystemService(NotificationManager::class.java).notify(id, notification)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.download_channel),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Progres unduhan video PortTube"
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun formatSize(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) "%.2f GB".format(mb / 1024.0) else "%.1f MB".format(mb)
    }

    companion object {
        private const val CHANNEL_ID = "porttube_downloads"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_URL = "extra_url"
        private val activeDownloads = ConcurrentHashMap<String, Int>()

        private fun downloadKey(title: String, url: String) = "$title|${url.hashCode()}"

        fun start(context: Context, title: String, url: String) {
            val intent = Intent(context, DownloadService::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_URL, url)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
