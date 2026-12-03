package com.kerenpandi.porttube

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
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

    /** Subscribe to a channel using the signed-in YouTube account. */
    fun subscribeChannel(token: String, channelId: String): String? =
        changeChannelSubscription(token, channelId, subscribe = true)

    /** Unsubscribe from a channel using the signed-in YouTube account. */
    fun unsubscribeChannel(token: String, channelId: String): String? =
        changeChannelSubscription(token, channelId, subscribe = false)

    private fun changeChannelSubscription(token: String, channelId: String, subscribe: Boolean): String? {
        if (channelId.isBlank()) return "ID channel YouTube tidak ditemukan"
        try {
            if (subscribe) {
                val payload = org.json.JSONObject().put("snippet",
                    org.json.JSONObject().put("resourceId",
                        org.json.JSONObject()
                            .put("kind", "youtube#channel")
                            .put("channelId", channelId)))
                val request = Request.Builder()
                    .url("https://www.googleapis.com/youtube/v3/subscriptions?part=snippet")
                    .header("Authorization", "Bearer $token")
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                http.newCall(request).execute().use { response ->
                    if (response.isSuccessful) return null
                    val body = response.body?.string().orEmpty()
                    return "Gagal subscribe (${response.code}): ${body.take(220)}"
                }
            }

            val lookup = Request.Builder()
                .url("https://www.googleapis.com/youtube/v3/subscriptions?part=id&mine=true&forChannelId=${java.net.URLEncoder.encode(channelId, "UTF-8")}")
                .header("Authorization", "Bearer $token")
                .get().build()
            val subscriptionId = http.newCall(lookup).execute().use { response ->
                if (!response.isSuccessful) return "Gagal memeriksa subscription (${response.code})"
                val json = org.json.JSONObject(response.body?.string().orEmpty())
                val items = json.optJSONArray("items")
                if (items == null || items.length() == 0) null else items.getJSONObject(0).optString("id")
            } ?: return "Subscription channel tidak ditemukan"

            val delete = Request.Builder()
                .url("https://www.googleapis.com/youtube/v3/subscriptions?id=${java.net.URLEncoder.encode(subscriptionId, "UTF-8")}")
                .header("Authorization", "Bearer $token")
                .delete().build()
            http.newCall(delete).execute().use { response ->
                if (response.isSuccessful || response.code == 204) return null
                return "Gagal unsubscribe (${response.code}): ${response.body?.string().orEmpty().take(180)}"
            }
        } catch (e: Exception) {
            return e.message ?: e.toString()
        }
    }
}
