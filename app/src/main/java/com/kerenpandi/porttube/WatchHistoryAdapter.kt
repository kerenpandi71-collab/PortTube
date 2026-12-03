package com.kerenpandi.porttube

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide

class WatchHistoryAdapter(
    private var entries: List<WatchHistoryEntry>,
    private val onClick: (WatchHistoryEntry) -> Unit
) : RecyclerView.Adapter<WatchHistoryAdapter.Holder>() {

    fun submitEntries(newEntries: List<WatchHistoryEntry>) {\n        entries = newEntries\n        notifyDataSetChanged()\n    }\n\n    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val thumbnail: ImageView = view.findViewById(R.id.history_thumb)
        val title: TextView = view.findViewById(R.id.history_title)
        val channel: TextView = view.findViewById(R.id.history_channel)
        val progress: ProgressBar = view.findViewById(R.id.history_progress)
        val position: TextView = view.findViewById(R.id.history_position)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_watch_history, parent, false))

    override fun getItemCount(): Int = entries.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val entry = entries[position]
        holder.title.text = entry.title
        holder.channel.text = entry.uploaderName.ifBlank { "Video yang pernah ditonton" }
        Glide.with(holder.thumbnail).load(entry.thumbnailUrl)
            .centerCrop().placeholder(R.color.thumb_bg).into(holder.thumbnail)

        val percent = if (entry.durationMs > 0L)
            (entry.positionMs * 100L / entry.durationMs).coerceIn(0L, 100L).toInt() else 0
        holder.progress.max = 100
        holder.progress.progress = percent
        holder.progress.visibility = if (entry.durationMs > 0L) View.VISIBLE else View.GONE
        val positionText = formatTime(entry.positionMs)
        val durationText = if (entry.durationMs > 0L) " / " + formatTime(entry.durationMs) else ""
        holder.position.text = if (percent >= 95) "Selesai ditonton" else "Lanjutkan • $positionText$durationText"
        holder.itemView.setOnClickListener { onClick(entry) }
    }

    private fun formatTime(ms: Long): String {
        val seconds = (ms / 1000L).coerceAtLeast(0L)
        val hours = seconds / 3600L
        val minutes = (seconds % 3600L) / 60L
        val remainder = seconds % 60L
        return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, remainder)
        else "%d:%02d".format(minutes, remainder)
    }
}
