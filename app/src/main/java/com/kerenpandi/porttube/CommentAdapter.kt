package com.kerenpandi.porttube

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import org.schabi.newpipe.extractor.comments.CommentsInfoItem

class CommentAdapter : RecyclerView.Adapter<CommentAdapter.VH>() {

    private val items = ArrayList<CommentsInfoItem>()

    fun setItems(list: List<CommentsInfoItem>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    fun addItems(list: List<CommentsInfoItem>) {
        items.addAll(list)
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val avatar: ImageView = v.findViewById(R.id.c_avatar)
        val name: TextView = v.findViewById(R.id.c_name)
        val text: TextView = v.findViewById(R.id.c_text)
        val meta: TextView = v.findViewById(R.id.c_meta)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_comment, parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]

        val name = item.uploaderName ?: "Anonim"
        val date = item.textualUploadDate ?: ""
        var header = listOfNotNull(name, date.ifEmpty { null }).joinToString(" · ")
        if (item.isPinned) header += " · 📌"
        if (item.isHeartedByUploader) header += " ❤️"
        holder.name.text = header

        holder.text.text = item.commentText.content

        val likes = if (item.likeCount > 0) "👍 ${VideoAdapter.formatViews(item.likeCount.toLong())}" else ""
        val replies = if (item.replyCount > 0) "${item.replyCount} balasan" else ""
        holder.meta.text = listOfNotNull(likes.ifEmpty { null }, replies.ifEmpty { null }).joinToString(" · ")

        val avatarUrl = item.uploaderAvatars.maxByOrNull { it.height }?.url ?: ""
        Glide.with(holder.avatar)
            .load(avatarUrl)
            .circleCrop()
            .placeholder(R.color.thumb_bg)
            .into(holder.avatar)
    }
}
