package com.saiesh.tele.presentation.media

import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.saiesh.tele.R
import com.saiesh.tele.core.stream.StreamProxyService
import com.saiesh.tele.domain.model.ChatFolderItem
import com.saiesh.tele.domain.model.ContentFilter
import com.saiesh.tele.domain.model.ContentSort
import com.saiesh.tele.domain.model.MediaItem
import com.saiesh.tele.domain.model.MediaType
import com.saiesh.tele.domain.model.VideoChatItem
import com.saiesh.tele.presentation.media.adapter.ChatChipAdapter
import com.saiesh.tele.presentation.media.adapter.ContentListAdapter
import com.saiesh.tele.presentation.media.adapter.FolderAdapter
import com.saiesh.tele.presentation.media.dialog.ChatsFilterDialogFragment
import com.saiesh.tele.presentation.media.dialog.ConfirmDeleteDialogFragment
import com.saiesh.tele.presentation.media.dialog.MediaContextMenuDialogFragment
import com.saiesh.tele.presentation.media.dialog.MediaDetailsDialogFragment
import kotlinx.coroutines.launch

class BrowseFragment :
    Fragment(R.layout.fragment_browse),
    MediaContextMenuDialogFragment.Listener,
    ConfirmDeleteDialogFragment.Listener {
    private val mediaViewModel: MediaViewModel by activityViewModels()

    private lateinit var folderAdapter: FolderAdapter
    private lateinit var chatAdapter: ChatChipAdapter
    private lateinit var contentAdapter: ContentListAdapter

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)

        val foldersList = view.findViewById<RecyclerView>(R.id.folders_list)
        val chatsStrip = view.findViewById<RecyclerView>(R.id.chats_strip)
        val contentsList = view.findViewById<RecyclerView>(R.id.contents_list)
        val headerFolderTitle = view.findViewById<TextView>(R.id.header_folder_title)
        val selectedChatTitle = view.findViewById<TextView>(R.id.selected_chat_title)
        val btnSettingsSearch = view.findViewById<TextView>(R.id.btn_settings_search)
        val filterAll = view.findViewById<TextView>(R.id.content_filter_all)
        val filterVideos = view.findViewById<TextView>(R.id.content_filter_videos)
        val filterLinks = view.findViewById<TextView>(R.id.content_filter_links)
        val sortToggle = view.findViewById<TextView>(R.id.content_sort_toggle)
        val loading = view.findViewById<ProgressBar>(R.id.contents_loading)
        val empty = view.findViewById<TextView>(R.id.contents_empty)

        folderAdapter = FolderAdapter(::handleFolderClick)
        chatAdapter = ChatChipAdapter(::handleChatClick)
        contentAdapter =
            ContentListAdapter(
                onClick = ::showContextMenu,
                onLongClick = ::showContextMenu,
            )

        foldersList.layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.VERTICAL, false)
        foldersList.adapter = folderAdapter
        foldersList.itemAnimator = null

        chatsStrip.layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
        chatsStrip.adapter = chatAdapter
        chatsStrip.itemAnimator = null

        val contentLayoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.VERTICAL, false)
        contentsList.layoutManager = contentLayoutManager
        contentsList.adapter = contentAdapter
        contentsList.itemAnimator = null
        contentsList.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                override fun onScrolled(
                    recyclerView: RecyclerView,
                    dx: Int,
                    dy: Int,
                ) {
                    if (dy <= 0) return
                    val total = contentLayoutManager.itemCount
                    val lastVisible = contentLayoutManager.findLastVisibleItemPosition()
                    if (lastVisible >= total - LOAD_MORE_THRESHOLD) {
                        mediaViewModel.loadMoreIfNeeded()
                    }
                }
            },
        )

        btnSettingsSearch.setOnClickListener { openFilterMenu() }
        filterAll.setOnClickListener { mediaViewModel.setContentFilter(ContentFilter.All) }
        filterVideos.setOnClickListener { mediaViewModel.setContentFilter(ContentFilter.Videos) }
        filterLinks.setOnClickListener { mediaViewModel.setContentFilter(ContentFilter.Links) }
        sortToggle.setOnClickListener { mediaViewModel.cycleContentSort() }

        mediaViewModel.initialize()

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    mediaViewModel.uiState.collect { state ->
                        headerFolderTitle.text = state.selectedFolderTitle
                        selectedChatTitle.text = state.selectedChatTitle
                        folderAdapter.submitList(state.folders)
                        chatAdapter.submitList(state.visibleChats)
                        contentAdapter.submitList(state.visibleItems)

                        filterAll.isSelected = state.contentFilter == ContentFilter.All
                        filterVideos.isSelected = state.contentFilter == ContentFilter.Videos
                        filterLinks.isSelected = state.contentFilter == ContentFilter.Links

                        val videoCount = state.allItems.count { it.type == MediaType.Video }
                        val linkCount = state.allItems.count { it.type == MediaType.Link }
                        filterAll.text = "${getString(R.string.content_filter_all)} (${state.allItems.size})"
                        filterVideos.text = "${getString(R.string.content_filter_videos)} ($videoCount)"
                        filterLinks.text = "${getString(R.string.content_filter_links)} ($linkCount)"
                        sortToggle.text =
                            when (state.contentSort) {
                                ContentSort.Recent -> getString(R.string.sort_recent)
                                ContentSort.NameAsc -> getString(R.string.sort_name_asc)
                                ContentSort.NameDesc -> getString(R.string.sort_name_desc)
                            }

                        loading.visibility = if (state.isLoading && state.visibleItems.isEmpty()) View.VISIBLE else View.GONE
                        empty.visibility = if (!state.isLoading && state.visibleItems.isEmpty()) View.VISIBLE else View.GONE
                    }
                }
                launch {
                    mediaViewModel.events.collect { message ->
                        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }

        chatsStrip.post {
            if (isAdded) {
                chatsStrip.requestFocus()
            }
        }
    }

    fun openFilterMenu() {
        if (!isAdded) return
        if (childFragmentManager.findFragmentByTag(TAG_FILTER_MENU) != null) return
        ChatsFilterDialogFragment().show(childFragmentManager, TAG_FILTER_MENU)
    }

    private fun handleFolderClick(folder: ChatFolderItem) {
        mediaViewModel.selectFolder(folder.id, folder.title)
    }

    private fun handleChatClick(chat: VideoChatItem) {
        if (chat.isSavedMessages) {
            mediaViewModel.load()
        } else {
            mediaViewModel.loadChat(chat.chatId, chat.title)
        }
    }

    private fun resolvePlaybackUri(item: MediaItem): Uri? {
        if (item.type == MediaType.Link) {
            val url = item.externalUrl ?: return null
            val uri = url.toUri()
            return if (uri.scheme == "http" || uri.scheme == "https") uri else null
        }
        val streamUrl = mediaViewModel.getStreamUrl(item) ?: return null
        return streamUrl.toUri()
    }

    private fun showContextMenu(item: MediaItem) {
        if (childFragmentManager.findFragmentByTag(TAG_CONTEXT_MENU) != null) return
        MediaContextMenuDialogFragment
            .newInstance(item)
            .show(childFragmentManager, TAG_CONTEXT_MENU)
    }

    override fun onContextPlayWithMpv(item: MediaItem) {
        if (!isAdded) return
        val uri = resolvePlaybackUri(item)
        if (uri == null) {
            Toast.makeText(requireContext(), R.string.toast_stream_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        if (item.type == MediaType.Video) {
            StreamProxyService.start(requireContext())
        }
        PlayerLauncher.playWithMpv(requireContext(), item, uri)
    }

    override fun onContextOpenWithOther(item: MediaItem) {
        if (!isAdded) return
        val uri = resolvePlaybackUri(item)
        if (uri == null) {
            Toast.makeText(requireContext(), R.string.toast_stream_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        if (item.type == MediaType.Video) {
            StreamProxyService.start(requireContext())
        }
        PlayerLauncher.openWithChooser(requireContext(), item, uri)
    }

    override fun onContextDetails(item: MediaItem) {
        if (childFragmentManager.findFragmentByTag(TAG_DETAILS_DIALOG) != null) return
        MediaDetailsDialogFragment
            .newInstance(item)
            .show(childFragmentManager, TAG_DETAILS_DIALOG)
    }

    override fun onContextDelete(item: MediaItem) {
        if (childFragmentManager.findFragmentByTag(TAG_CONFIRM_DELETE) != null) return
        ConfirmDeleteDialogFragment
            .newInstance(item)
            .show(childFragmentManager, TAG_CONFIRM_DELETE)
    }

    override fun onConfirmDelete(item: MediaItem) {
        mediaViewModel.deleteItem(item) { error ->
            requireActivity().runOnUiThread {
                if (!isAdded) return@runOnUiThread
                Toast
                    .makeText(
                        requireContext(),
                        error ?: getString(R.string.toast_deleted),
                        Toast.LENGTH_SHORT,
                    ).show()
            }
        }
    }

    companion object {
        private const val LOAD_MORE_THRESHOLD = 6
        private const val TAG_CONTEXT_MENU = "context_menu"
        private const val TAG_DETAILS_DIALOG = "details_dialog"
        private const val TAG_CONFIRM_DELETE = "confirm_delete"
        private const val TAG_FILTER_MENU = "filter_menu"
    }
}
