package com.kerenpandi.porttube

import android.app.Application
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class PortTubeApp : Application() {

    override fun onCreate() {
        super.onCreate()
        try {
            NewPipe.init(DownloaderImpl(), Localization("id", "ID"), ContentCountry("ID"))
        } catch (e: Exception) {
            AppErrorLog.record(this, "Inisialisasi NewPipe", e.message ?: e.toString(), e)
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<SubscriptionNotificationWorker>(12, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "porttube_subscription_notifications",
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            AppErrorLog.record(this, "Crash tidak tertangani: " + thread.name, throwable.message ?: throwable.toString(), throwable)
            previousHandler?.uncaughtException(thread, throwable)
        }
    }
}
