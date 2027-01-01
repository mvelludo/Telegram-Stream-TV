package com.saiesh.tele.presentation.media.dialog

import android.os.Bundle
import android.view.View
import android.widget.TextView
import com.saiesh.tele.R
import com.saiesh.tele.domain.model.MediaItem

class MediaContextMenuDialogFragment : BaseMediaDialogFragment(R.layout.dialog_media_context_menu) {
    interface Listener {
        fun onContextPlayWithMpv(item: MediaItem)

        fun onContextOpenWithOther(item: MediaItem)

        fun onContextDetails(item: MediaItem)

        fun onContextDelete(item: MediaItem)
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        view.findViewById<View>(R.id.context_menu_overlay).setOnClickListener { dismiss() }
        view.findViewById<TextView>(R.id.context_menu_title).text = mediaItem.title
        val subtitleView = view.findViewById<TextView>(R.id.context_menu_subtitle)
        val sub = mediaItem.subtitle ?: mediaItem.externalUrl
        if (!sub.isNullOrBlank()) {
            subtitleView.text = sub
            subtitleView.visibility = View.VISIBLE
        } else {
            subtitleView.visibility = View.GONE
        }

        val playMpv = view.findViewById<TextView>(R.id.context_menu_play_mpv)
        val openOther = view.findViewById<TextView>(R.id.context_menu_open_other)
        val details = view.findViewById<TextView>(R.id.context_menu_details)
        val delete = view.findViewById<TextView>(R.id.context_menu_delete)

        playMpv.setOnClickListener {
            (parentFragment as? Listener)?.onContextPlayWithMpv(mediaItem)
            dismiss()
        }
        openOther.setOnClickListener {
            (parentFragment as? Listener)?.onContextOpenWithOther(mediaItem)
            dismiss()
        }
        details.setOnClickListener {
            dismiss()
            (parentFragment as? Listener)?.onContextDetails(mediaItem)
        }
        delete.setOnClickListener {
            dismiss()
            (parentFragment as? Listener)?.onContextDelete(mediaItem)
        }

        playMpv.requestFocus()
    }

    companion object {
        fun newInstance(item: MediaItem): MediaContextMenuDialogFragment =
            MediaContextMenuDialogFragment().apply {
                arguments = Bundle().apply { putSerializable(ARG_ITEM, item) }
            }
    }
}
