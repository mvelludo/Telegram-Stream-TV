package com.saiesh.tele.presentation.media.adapter

import android.text.format.Formatter
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.saiesh.tele.R
import com.saiesh.tele.domain.model.MediaItem
import com.saiesh.tele.domain.model.MediaType
import com.saiesh.tele.domain.model.formatDuration
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MILLIS_PER_SECOND = 1000L

class ContentListAdapter(
    private val onClick: (MediaItem) -> Unit,
    private val onLongClick: (MediaItem) -> Unit,
) : ListAdapter<MediaItem, ContentListAdapter.ContentViewHolder>(DIFF) {
    class ContentViewHolder(
        view: View,
    ) : RecyclerView.ViewHolder(view) {
        val badge: TextView = view.findViewById(R.id.content_badge)
        val title: TextView = view.findViewById(R.id.content_title)
        val meta: TextView = view.findViewById(R.id.content_meta)
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): ContentViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_content_row, parent, false)
        return ContentViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: ContentViewHolder,
        position: Int,
    ) {
        val item = getItem(position)
        val ctx = holder.itemView.context
        if (item.type == MediaType.Link) {
            holder.badge.setText(R.string.badge_link)
            holder.badge.setBackgroundResource(R.drawable.badge_link_background)
        } else {
            holder.badge.setText(R.string.badge_video)
            holder.badge.setBackgroundResource(R.drawable.badge_video_background)
        }
        holder.title.text = item.title
        holder.meta.text = buildMetaLine(ctx, item)
        holder.itemView.setOnClickListener { onClick(item) }
        holder.itemView.setOnLongClickListener {
            onLongClick(item)
            true
        }
    }

    private fun buildMetaLine(
        ctx: android.content.Context,
        item: MediaItem,
    ): String {
        val parts = mutableListOf<String>()
        if (item.type == MediaType.Link) {
            item.subtitle?.takeIf { it.isNotBlank() }?.let(parts::add)
        }
        if (item.durationSeconds > 0) {
            parts.add(formatDuration(item.durationSeconds))
        }
        if (item.fileSizeBytes > 0L) {
            parts.add(Formatter.formatShortFileSize(ctx, item.fileSizeBytes))
        }
        if (item.date > 0) {
            val formatted = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(item.date * MILLIS_PER_SECOND))
            parts.add(formatted)
        }
        return parts.joinToString("  ·  ")
    }

    companion object {
        private val DIFF =
            object : DiffUtil.ItemCallback<MediaItem>() {
                override fun areItemsTheSame(
                    oldItem: MediaItem,
                    newItem: MediaItem,
                ): Boolean = oldItem.stableKey == newItem.stableKey

                override fun areContentsTheSame(
                    oldItem: MediaItem,
                    newItem: MediaItem,
                ): Boolean = oldItem == newItem
            }
    }
}
