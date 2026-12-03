package com.kerenpandi.porttube

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.exoplayer.ExoPlayer

/**
 * Singleton pemutar: satu instance ExoPlayer dipakai ulang di seluruh aplikasi
 * sehingga audio tetap berjalan di latar belakang dan ganti video lebih cepat.
 */
object PlayerHolder {

    private var player: ExoPlayer? = null

    fun get(context: Context): ExoPlayer {
        val existing = player
        if (existing != null) return existing
        val created = ExoPlayer.Builder(context.applicationContext).build()
        created.setAudioAttributes(AudioAttributes.DEFAULT, true)
        player = created
        return created
    }

    fun current(): ExoPlayer? = player

    fun release() {
        player?.release()
        player = null
    }
}
