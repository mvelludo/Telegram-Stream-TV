package com.saiesh.tele.presentation.media.dialog

import android.graphics.Color
import android.os.Bundle
import android.text.format.Formatter
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.saiesh.tele.R
import com.saiesh.tele.domain.model.ChatFilter
import com.saiesh.tele.presentation.media.MediaViewModel
import kotlinx.coroutines.launch

class ChatsFilterDialogFragment : DialogFragment(R.layout.dialog_chats_filter) {
    private val mediaViewModel: MediaViewModel by activityViewModels()

    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        }
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        view.findViewById<View>(R.id.filter_overlay).setOnClickListener { dismiss() }
        val searchInput = view.findViewById<EditText>(R.id.filter_search_input)
        val filterAll = view.findViewById<TextView>(R.id.filter_all)
        val filterVideos = view.findViewById<TextView>(R.id.filter_videos)
        val filterLinks = view.findViewById<TextView>(R.id.filter_links)
        val refreshBtn = view.findViewById<TextView>(R.id.filter_refresh_chats)
        val cacheInfo = view.findViewById<TextView>(R.id.filter_cache_info)
        val clearCacheBtn = view.findViewById<TextView>(R.id.filter_clear_cache)

        searchInput.setText(mediaViewModel.uiState.value.chatSearchQuery)
        searchInput.addTextChangedListener {
            mediaViewModel.setChatSearchQuery(it?.toString().orEmpty())
        }

        filterAll.setOnClickListener {
            mediaViewModel.setChatFilter(ChatFilter.All)
            dismiss()
        }
        filterVideos.setOnClickListener {
            mediaViewModel.setChatFilter(ChatFilter.WithVideos)
            dismiss()
        }
        filterLinks.setOnClickListener {
            mediaViewModel.setChatFilter(ChatFilter.WithLinks)
            dismiss()
        }
        refreshBtn.setOnClickListener {
            mediaViewModel.refreshChats()
            dismiss()
        }
        clearCacheBtn.setOnClickListener {
            mediaViewModel.clearMediaCache()
        }

        mediaViewModel.refreshCacheSize()

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                mediaViewModel.uiState.collect { state ->
                    filterAll.text = formatFilterLabel(getString(R.string.filter_all_chats), state.chatFilter == ChatFilter.All)
                    filterVideos.text = formatFilterLabel(getString(R.string.filter_with_videos), state.chatFilter == ChatFilter.WithVideos)
                    filterLinks.text = formatFilterLabel(getString(R.string.filter_with_links), state.chatFilter == ChatFilter.WithLinks)
                    val formatted = Formatter.formatShortFileSize(requireContext(), state.cacheSizeBytes)
                    cacheInfo.text = getString(R.string.filter_cache_size, formatted)
                }
            }
        }

        when (mediaViewModel.uiState.value.chatFilter) {
            ChatFilter.All -> filterAll.requestFocus()
            ChatFilter.WithVideos -> filterVideos.requestFocus()
            ChatFilter.WithLinks -> filterLinks.requestFocus()
        }
    }

    private fun formatFilterLabel(
        label: String,
        active: Boolean,
    ): String = if (active) "● $label" else label
}
