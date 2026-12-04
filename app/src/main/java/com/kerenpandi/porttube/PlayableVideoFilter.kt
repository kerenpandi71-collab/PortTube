package com.kerenpandi.porttube

import android.content.Context
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem

/**
 * Fast feed filtering.
 *
 * Never resolve StreamInfo for every item while building a feed: each extraction
 * performs network requests and doing that sequentially can leave the user waiting
 * for minutes. Keep stream candidates and resolve their playable streams only
 * after the user opens a video. Playlist cards are excluded because this player
 * currently opens individual videos only.
 */
object PlayableVideoFilter {

    fun filter(context: Context, items: List<InfoItem>, source: String): List<InfoItem> {
        return items.filterNot { it is PlaylistInfoItem }
    }
}
