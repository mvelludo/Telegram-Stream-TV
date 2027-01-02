package com.saiesh.tele.presentation.media.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.saiesh.tele.R
import com.saiesh.tele.domain.model.VideoChatItem

class ChatChipAdapter(
    private val onClick: (VideoChatItem) -> Unit,
    private val onLongClick: (VideoChatItem) -> Unit,
) : ListAdapter<VideoChatItem, ChatChipAdapter.ChatViewHolder>(DIFF) {
    class ChatViewHolder(
        val textView: TextView,
    ) : RecyclerView.ViewHolder(textView)

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): ChatViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_chat_chip, parent, false) as TextView
        return ChatViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: ChatViewHolder,
        position: Int,
    ) {
        val item = getItem(position)
        val displayTitle =
            if (item.isSavedMessages) {
                holder.textView.context.getString(R.string.saved_messages)
            } else {
                item.title
            }
        holder.textView.text = if (item.isFavorite) "★ $displayTitle" else displayTitle
        holder.textView.isSelected = item.isSelected
        holder.textView.setOnClickListener { onClick(item) }
        holder.textView.setOnLongClickListener {
            onLongClick(item)
            true
        }
    }

    companion object {
        private val DIFF =
            object : DiffUtil.ItemCallback<VideoChatItem>() {
                override fun areItemsTheSame(
                    oldItem: VideoChatItem,
                    newItem: VideoChatItem,
                ): Boolean = oldItem.chatId == newItem.chatId

                override fun areContentsTheSame(
                    oldItem: VideoChatItem,
                    newItem: VideoChatItem,
                ): Boolean = oldItem == newItem
            }
    }
}
