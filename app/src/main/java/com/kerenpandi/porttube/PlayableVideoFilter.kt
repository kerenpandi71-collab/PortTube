package com.kerenpandi.porttube

import android.content.Context
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.ConcurrentHashMap

/**
 * Reject videos only when NewPipe explicitly reports them unavailable or
 * successfully extracts them but exposes no source supported by PlayerActivity.
 * Transient network/parser failures are kept so one bad request cannot empty a feed.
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
                "Menyembunyikan $rejected dari $checked video yang dinyatakan tidak tersedia atau tidak memiliki stream yang didukung."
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
            val hasDash = !info.dashMpdUrl.isNullOrEmpty()
            progressiveWithAudio || hasHls || hasDash
        } catch (_: ContentNotAvailableException) {
            false
        } catch (_: Exception) {
            // Network, rate-limit, and parser failures are inconclusive, not proof
            // that the video is unplayable. Keep it and let playback report errors.
            true
        }
    }
}
