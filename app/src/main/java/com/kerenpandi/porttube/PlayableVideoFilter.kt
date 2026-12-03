package com.kerenpandi.porttube

import android.content.Context
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.ConcurrentHashMap

/**
 * Fail-closed validation for videos shown in lists.
 * A result is kept only when NewPipe can extract it and the extractor exposes
 * a source supported by PlayerActivity.
 */
object PlayableVideoFilter {
    private val validationCache = ConcurrentHashMap<String, Boolean>()

    fun filter(context: Context, items: List<InfoItem>, source: String): List<InfoItem> {
        var checked = 0
        var rejected = 0
        val result = items.filter { item ->
            if (item !is StreamInfoItem) {
                // Keep channel results; they are navigation targets, not videos.
                item !is org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
            } else {
                checked++
                val playable = validationCache[item.url] ?: validate(item.url).also {
                    // Cache only positive results; temporary network failures can be retried later.
                    if (it) validationCache[item.url] = true
                }
                if (!playable) rejected++
                playable
            }
        }

        if (rejected > 0) {
            AppErrorLog.record(
                context,
                source,
                "Menyembunyikan $rejected dari $checked video karena ekstraksi gagal atau tidak memiliki stream yang didukung."
            )
        }
        return result
    }

    private fun validate(url: String): Boolean {
        return try {
            val info = StreamInfo.getInfo(ServiceList.YouTube, url)
            val progressiveWithAudio = info.videoStreams.any {
                !it.isVideoOnly && !it.content.isNullOrEmpty()
            }
            val hasHls = !info.hlsUrl.isNullOrEmpty()
            val hasDash = !info.dashMpdUrl.isNullOrEmpty() &&
                info.videoStreams.isNotEmpty() && info.audioStreams.isNotEmpty()
            progressiveWithAudio || hasHls || hasDash
        } catch (_: Exception) {
            false
        }
    }
}
