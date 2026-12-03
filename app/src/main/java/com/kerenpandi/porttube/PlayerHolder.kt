package com.kerenpandi.porttube

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession

/**
 * Singleton pemutar: satu instance ExoPlayer dipakai ulang di seluruh aplikasi
 * sehingga audio tetap berjalan di latar belakang dan ganti video lebih cepat.
 */
object PlayerHolder {

    private var player: ExoPlayer? = null
    private var session: MediaSession? = null

    fun get(context: Context): ExoPlayer {
        val existing = player
        if (existing != null) return existing
        val created = ExoPlayer.Builder(context.applicationContext).build()
        created.setAudioAttributes(AudioAttributes.DEFAULT, true)
        player = created
        // MediaSession -> kartu media muncul di panel QS + lockscreen
        session = MediaSession.Builder(context.applicationContext, created).build()
        return created
    }

    fun current(): ExoPlayer? = player

    fun session(): MediaSession? = session

    fun release() {
        session?.release()
        session = null
        player?.release()
        player = null
    }
}
