package com.kerenpandi.porttube

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Aksi interaksi video via YouTube Data API v3 (OAuth youtube.force-ssl).
 */
object YouTubeActions {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** Like video. null = sukses, selain itu pesan error. */
    fun likeVideo(token: String, videoId: String): String? {
        if (videoId.isEmpty()) return "URL video tidak dikenali"
        try {
            val req = Request.Builder()
                .url("https://www.googleapis.com/youtube/v3/videos/rate?id=$videoId&rating=like")
                .header("Authorization", "Bearer $token")
                .post(ByteArray(0).toRequestBody(null))
                .build()
            http.newCall(req).execute().use { resp ->
                if (resp.isSuccessful || resp.code == 204) return null
                val body = resp.body?.string() ?: ""
                return when (resp.code) {
                    401 -> "Login kedaluwarsa (401) — coba lagi"
                    403 -> "Ditolak (403). Cek OAuth Client ID Android + SHA-1 di Google Cloud. Detail: ${body.take(250)}"
                    else -> "Gagal like (${resp.code}): ${body.take(250)}"
                }
            }
        } catch (e: Exception) {
            return e.message ?: e.toString()
        }
    }
}
