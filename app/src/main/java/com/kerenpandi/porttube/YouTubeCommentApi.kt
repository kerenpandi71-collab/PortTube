package com.kerenpandi.porttube

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Komentar via YouTube Data API v3 (jalur resmi Google, butuh OAuth token scope youtube.force-ssl).
 */
object YouTubeCommentApi {

    private const val BASE = "https://www.googleapis.com/youtube/v3"
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val JSON = "application/json; charset=utf-8".toMediaTypeOrNull()

    /**
     * Kirim komentar ke video.
     * @return null kalau sukses, atau pesan error kalau gagal.
     */
    fun postComment(token: String, videoId: String, channelIdHint: String?, text: String): String? {
        if (videoId.isEmpty()) return "URL video tidak dikenali"
        if (text.isBlank()) return "Komentar kosong"
        try {
            // butuh channelId milik video (biaya kuota videos.list = 1 unit)
            var channelId: String? = channelIdHint?.takeIf { it.startsWith("UC") }
            if (channelId == null) {
                val req = Request.Builder()
                    .url("$BASE/videos?part=snippet&id=$videoId")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
                http.newCall(req).execute().use { resp ->
                    val body = resp.body?.string() ?: ""
                    if (!resp.isSuccessful) {
                        return if (resp.code == 401) "Login kedaluwarsa (401) — coba kirim lagi"
                        else "Gagal ambil info video (${resp.code}): ${body.take(250)}"
                    }
                    channelId = Regex("\"channelId\"\\s*:\\s*\"(UC[\\w-]+)\"").find(body)?.groupValues?.get(1)
                }
            }
            val chId = channelId ?: return "Channel ID video tidak ditemukan"

            val payload = JSONObject()
                .put(
                    "snippet", JSONObject()
                        .put("videoId", videoId)
                        .put("channelId", chId)
                        .put(
                            "topLevelComment", JSONObject()
                                .put("snippet", JSONObject().put("textOriginal", text))
                        )
                )

            val req = Request.Builder()
                .url("$BASE/commentThreads?part=snippet")
                .header("Authorization", "Bearer $token")
                .post(payload.toString().toRequestBody(JSON))
                .build()
            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string() ?: ""
                if (resp.isSuccessful) return null
                return when (resp.code) {
                    401 -> "Login kedaluwarsa (401) — coba kirim lagi"
                    403 -> "Ditolak (403). Cek: OAuth Client ID Android sudah dibuat + SHA-1 & package benar, atau komentar dimatikan pemilik video. Detail: ${body.take(300)}"
                    else -> "Gagal kirim komentar (${resp.code}): ${body.take(300)}"
                }
            }
        } catch (e: Exception) {
            return e.message ?: e.toString()
        }
    }
}
