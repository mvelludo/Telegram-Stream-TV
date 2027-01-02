package com.saiesh.tele.domain.model

import androidx.annotation.StringRes

data class UiMessage(
    @StringRes val resId: Int? = null,
    val formatArg: String? = null,
    val text: String? = null,
)

data class MediaUiState(
    val folders: List<ChatFolderItem> =
        listOf(
            ChatFolderItem(id = null, title = ALL_FOLDERS_TITLE, isAll = true, isSelected = true),
            ChatFolderItem(id = FAVORITES_FOLDER_ID, title = "Favorites", isAll = false, isFavorites = true),
        ),
    val selectedFolderId: Int? = null,
    val selectedFolderTitle: String = ALL_FOLDERS_TITLE,
    val allItems: List<MediaItem> = emptyList(),
    val visibleItems: List<MediaItem> = emptyList(),
    val contentFilter: ContentFilter = ContentFilter.All,
    val contentSort: ContentSort = ContentSort.Recent,
    val isLoading: Boolean = false,
    val selectedChatTitle: String = SAVED_MESSAGES_TITLE,
    val selectedChatId: Long? = null,
    val isSavedMessagesSelected: Boolean = true,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val nextFromMessageId: Long = 0L,
    val allChats: List<VideoChatItem> = emptyList(),
    val visibleChats: List<VideoChatItem> = emptyList(),
    val favoriteIds: Set<Long> = emptySet(),
    val chatFilter: ChatFilter = ChatFilter.All,
    val chatSearchQuery: String = "",
    val cacheSizeBytes: Long = 0L,
    val isSidebarLoading: Boolean = false,
)
