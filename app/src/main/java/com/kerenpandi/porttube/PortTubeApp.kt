package com.kerenpandi.porttube

import android.app.Application
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization

class PortTubeApp : Application() {

    override fun onCreate() {
        super.onCreate()
        try {
            NewPipe.init(DownloaderImpl(), Localization("id", "ID"), ContentCountry("ID"))
        } catch (e: Exception) {
            AppErrorLog.record(this, "Inisialisasi NewPipe", e.message ?: e.toString(), e)
        }
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            AppErrorLog.record(this, "Crash tidak tertangani: " + thread.name, throwable.message ?: throwable.toString(), throwable)
            previousHandler?.uncaughtException(thread, throwable)
        }
    }
}
