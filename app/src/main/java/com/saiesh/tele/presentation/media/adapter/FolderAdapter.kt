package com.saiesh.tele.presentation.media.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.saiesh.tele.R
import com.saiesh.tele.domain.model.ChatFolderItem

class FolderAdapter(
    private val onClick: (ChatFolderItem) -> Unit,
) : ListAdapter<ChatFolderItem, FolderAdapter.FolderViewHolder>(DIFF) {
    class FolderViewHolder(
        val textView: TextView,
    ) : RecyclerView.ViewHolder(textView)

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): FolderViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_folder, parent, false) as TextView
        return FolderViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: FolderViewHolder,
        position: Int,
    ) {
        val item = getItem(position)
        val ctx = holder.textView.context
        holder.textView.text =
            when {
                item.isAll -> ctx.getString(R.string.folder_all)
                item.isFavorites -> "★ ${ctx.getString(R.string.folder_favorites)}"
                else -> item.title
            }
        holder.textView.isSelected = item.isSelected
        holder.textView.setOnClickListener { onClick(item) }
    }

    companion object {
        private val DIFF =
            object : DiffUtil.ItemCallback<ChatFolderItem>() {
                override fun areItemsTheSame(
                    oldItem: ChatFolderItem,
                    newItem: ChatFolderItem,
                ): Boolean = oldItem.id == newItem.id

                override fun areContentsTheSame(
                    oldItem: ChatFolderItem,
                    newItem: ChatFolderItem,
                ): Boolean = oldItem == newItem
            }
    }
}
