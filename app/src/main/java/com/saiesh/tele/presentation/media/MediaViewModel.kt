package com.saiesh.tele.presentation.media

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saiesh.tele.R
import com.saiesh.tele.core.cache.TeleCache
import com.saiesh.tele.core.tdlib.TdLibClient
import com.saiesh.tele.data.mapper.MediaMapper
import com.saiesh.tele.data.repository.TeleRepositoryImpl
import com.saiesh.tele.data.store.FavoritesStore
import com.saiesh.tele.data.tdlib.CHAT_LIST_LIMIT
import com.saiesh.tele.data.tdlib.MAX_MEDIA_CACHE_BYTES
import com.saiesh.tele.domain.model.ALL_FOLDERS_TITLE
import com.saiesh.tele.domain.model.ChatFilter
import com.saiesh.tele.domain.model.ContentFilter
import com.saiesh.tele.domain.model.ContentSort
import com.saiesh.tele.domain.model.FAVORITES_FOLDER_ID
import com.saiesh.tele.domain.model.MediaItem
import com.saiesh.tele.domain.model.MediaType
import com.saiesh.tele.domain.model.MediaUiState
import com.saiesh.tele.domain.model.SAVED_MESSAGES_TITLE
import com.saiesh.tele.domain.model.UiMessage
import com.saiesh.tele.domain.model.VideoChatItem
import com.saiesh.tele.domain.repository.TeleRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

class MediaViewModel(
    private val repository: TeleRepository = TeleRepositoryImpl(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val _uiState = MutableStateFlow(MediaUiState())
    val uiState: StateFlow<MediaUiState> = _uiState.asStateFlow()
    private val _events = Channel<UiMessage>(Channel.BUFFERED)
    val events: Flow<UiMessage> = _events.receiveAsFlow()
    private val pageSize = 40

    @Volatile private var isInitialized = false

    @Volatile private var loadGeneration = 0

    @Volatile private var sidebarGeneration = 0

    private var favoritesStore: FavoritesStore? = null
    private var sidebarRefreshJob: Job? = null

    private fun isMessageInSelectedChat(chatId: Long): Boolean {
        val state = _uiState.value
        return if (state.isSavedMessagesSelected) {
            repository.getCachedSavedMessagesChatId() == chatId
        } else {
            chatId == state.selectedChatId
        }
    }

    private val newMessageHandler: (TdApi.UpdateNewMessage) -> Unit = { update ->
        val message = update.message
        val mapped = MediaMapper.mapMessageAll(message)
        if (mapped.isNotEmpty()) {
            val chatInSidebar = _uiState.value.allChats.any { it.chatId == message.chatId }
            if (!chatInSidebar && _uiState.value.selectedFolderId == null) {
                triggerSidebarRefresh()
            }
            if (isMessageInSelectedChat(message.chatId)) {
                _uiState.update { current ->
                    val merged =
                        (mapped + current.allItems)
                            .distinctBy { it.stableKey }
                            .sortedByDescending { it.messageId }
                    current.copy(
                        allItems = merged,
                        visibleItems = applyItemsFilterAndSort(merged, current.contentFilter, current.contentSort),
                    )
                }
            }
        }
    }

    private val deleteMessageHandler: (TdApi.UpdateDeleteMessages) -> Unit = { update ->
        if (update.isPermanent) {
            if (isMessageInSelectedChat(update.chatId)) {
                _uiState.update { current ->
                    val filtered =
                        current.allItems.filterNot {
                            it.chatId == update.chatId && update.messageIds.contains(it.messageId)
                        }
                    current.copy(
                        allItems = filtered,
                        visibleItems = applyItemsFilterAndSort(filtered, current.contentFilter, current.contentSort),
                    )
                }
            }
            if (_uiState.value.selectedFolderId != FAVORITES_FOLDER_ID) {
                triggerSidebarRefresh()
            }
        }
    }

    private val chatUpdateHandler: (TdApi.Object?) -> Unit = { update ->
        when (update) {
            is TdApi.UpdateChatFolders -> {
                refreshFolders()
                if (_uiState.value.selectedFolderId != FAVORITES_FOLDER_ID) {
                    triggerSidebarRefresh()
                }
            }

            is TdApi.UpdateNewChat,
            is TdApi.UpdateChatAddedToList,
            is TdApi.UpdateChatRemovedFromList,
            -> {
                if (_uiState.value.selectedFolderId != FAVORITES_FOLDER_ID) {
                    triggerSidebarRefresh()
                }
            }
        }
    }

    private fun triggerSidebarRefresh() {
        sidebarRefreshJob?.cancel()
        sidebarRefreshJob =
            viewModelScope.launch {
                delay(500)
                loadChats()
            }
    }

    init {
        TdLibClient.addNewMessageHandler(newMessageHandler)
        TdLibClient.addDeleteMessageHandler(deleteMessageHandler)
        TdLibClient.addUpdateHandler(chatUpdateHandler)
    }

    fun initialize(context: Context) {
        if (favoritesStore == null) {
            favoritesStore = FavoritesStore(context.applicationContext)
            val favIds = favoritesStore?.getFavoriteIds().orEmpty()
            _uiState.update { it.copy(favoriteIds = favIds) }
        }
        if (isInitialized) return
        isInitialized = true
        refreshFolders()
        loadCachedData()
        loadChats()
        refresh()
        refreshCacheSize()
        repository.enforceCacheLimit(MAX_MEDIA_CACHE_BYTES)
    }

    private fun refreshFolders() {
        val selectedId = _uiState.value.selectedFolderId
        val folders = repository.getChatFolders(selectedId)
        val activeStillExists =
            selectedId == null ||
                selectedId == FAVORITES_FOLDER_ID ||
                folders.any { it.id == selectedId }
        val effectiveId = if (activeStillExists) selectedId else null
        val effectiveTitle = folders.firstOrNull { it.id == effectiveId }?.title ?: ALL_FOLDERS_TITLE
        _uiState.update {
            it.copy(
                folders = folders.map { f -> f.copy(isSelected = f.id == effectiveId) },
                selectedFolderId = effectiveId,
                selectedFolderTitle = effectiveTitle,
            )
        }
    }

    private fun loadCachedData() {
        viewModelScope.launch(ioDispatcher) {
            val cachedChats = TeleCache.loadVideoChats()
            val cachedItems = TeleCache.loadMediaItems("saved")
            if (cachedChats != null || cachedItems != null) {
                val favIds = favoritesStore?.getFavoriteIds().orEmpty()
                _uiState.update { current ->
                    val allChats =
                        if (current.selectedFolderId == null && cachedChats != null) {
                            cachedChats.map { it.copy(isFavorite = it.chatId in favIds) }
                        } else {
                            current.allChats
                        }
                    val visibleChats = filterChats(allChats, current.chatFilter, current.chatSearchQuery)
                    val sortedItems = (cachedItems ?: current.allItems).sortedByDescending { it.messageId }
                    current.copy(
                        allChats = allChats,
                        visibleChats = visibleChats,
                        favoriteIds = favIds,
                        allItems = sortedItems,
                        visibleItems = applyItemsFilterAndSort(sortedItems, current.contentFilter, current.contentSort),
                    )
                }
            }
        }
    }

    override fun onCleared() {
        TdLibClient.removeNewMessageHandler(newMessageHandler)
        TdLibClient.removeDeleteMessageHandler(deleteMessageHandler)
        TdLibClient.removeUpdateHandler(chatUpdateHandler)
        repository.shutdown()
    }

    private fun sendError(message: String) {
        viewModelScope.launch { _events.send(UiMessage(text = message)) }
    }

    private fun sendMessage(
        resId: Int,
        formatArg: String? = null,
    ) {
        viewModelScope.launch { _events.send(UiMessage(resId = resId, formatArg = formatArg)) }
    }

    fun selectFolder(
        folderId: Int?,
        title: String,
    ) {
        if (_uiState.value.selectedFolderId == folderId) return
        _uiState.update { current ->
            current.copy(
                selectedFolderId = folderId,
                selectedFolderTitle = title,
                folders = current.folders.map { it.copy(isSelected = it.id == folderId) },
                allChats = emptyList(),
                visibleChats = emptyList(),
                isSidebarLoading = folderId != FAVORITES_FOLDER_ID,
            )
        }
        loadChats(autoSelectFirst = true)
    }

    fun getActiveChatItem(): VideoChatItem? {
        val state = _uiState.value
        val active =
            if (state.isSavedMessagesSelected) {
                state.allChats.firstOrNull { it.isSavedMessages }
            } else {
                state.allChats.firstOrNull { it.chatId == state.selectedChatId }
            }
        if (active != null) {
            return active.copy(isFavorite = active.chatId in state.favoriteIds)
        }
        val savedId = repository.getCachedSavedMessagesChatId()
        if (state.isSavedMessagesSelected && savedId != null) {
            return VideoChatItem(
                chatId = savedId,
                title = SAVED_MESSAGES_TITLE,
                isSavedMessages = true,
                isSelected = true,
                isFavorite = savedId in state.favoriteIds,
            )
        }
        val selectedId = state.selectedChatId ?: return null
        return VideoChatItem(
            chatId = selectedId,
            title = state.selectedChatTitle,
            isSavedMessages = false,
            isSelected = true,
            isFavorite = selectedId in state.favoriteIds,
        )
    }

    fun toggleFavoriteActiveChat() {
        val chat = getActiveChatItem() ?: return
        toggleFavorite(chat)
    }

    fun toggleFavorite(chat: VideoChatItem) {
        val store = favoritesStore ?: return
        val added = store.toggleFavorite(chat)
        val favIds = store.getFavoriteIds()
        _uiState.update { current ->
            val updatedAll =
                if (current.selectedFolderId == FAVORITES_FOLDER_ID) {
                    val selectedId = if (current.isSavedMessagesSelected) null else current.selectedChatId
                    store.getFavorites().map { fav ->
                        val isSelected = if (selectedId != null) fav.chatId == selectedId else fav.isSavedMessages
                        fav.copy(isSelected = isSelected, isFavorite = true)
                    }
                } else {
                    current.allChats.map { item -> item.copy(isFavorite = item.chatId in favIds) }
                }
            current.copy(
                favoriteIds = favIds,
                allChats = updatedAll,
                visibleChats = filterChats(updatedAll, current.chatFilter, current.chatSearchQuery),
            )
        }
        val label = chat.title
        sendMessage(if (added) R.string.fav_added_toast else R.string.fav_removed_toast, formatArg = label)
    }

    fun refresh() {
        _uiState.update {
            it.copy(
                isLoading = true,
                isLoadingMore = false,
                selectedChatTitle = SAVED_MESSAGES_TITLE,
                selectedChatId = null,
                isSavedMessagesSelected = true,
                hasMore = true,
                nextFromMessageId = 0L,
            )
        }
        val generation = ++loadGeneration
        repository.loadLatestMediaPaged(pageSize, null) { items, nextFromMessageId, error ->
            if (generation != loadGeneration) return@loadLatestMediaPaged
            val sorted = items.sortedByDescending { it.messageId }
            _uiState.update { current ->
                current.copy(
                    allItems = sorted,
                    visibleItems = applyItemsFilterAndSort(sorted, current.contentFilter, current.contentSort),
                    isLoading = false,
                    hasMore = nextFromMessageId != 0L,
                    nextFromMessageId = nextFromMessageId,
                )
            }
            error?.let(::sendError)
            if (error == null) {
                saveMediaCache(sorted, "saved")
            }
        }
    }

    fun load() {
        _uiState.update {
            it.copy(
                isSavedMessagesSelected = true,
                selectedChatId = null,
                selectedChatTitle = SAVED_MESSAGES_TITLE,
            )
        }
        updateSidebarSelection()
        refresh()
    }

    fun loadChat(
        chatId: Long,
        title: String,
    ) {
        val chatKey = chatId.toString()
        _uiState.update {
            it.copy(
                isLoading = true,
                isLoadingMore = false,
                selectedChatId = chatId,
                selectedChatTitle = title,
                isSavedMessagesSelected = false,
                hasMore = true,
                nextFromMessageId = 0L,
                allItems = emptyList(),
                visibleItems = emptyList(),
            )
        }
        updateSidebarSelection()
        val generation = ++loadGeneration

        viewModelScope.launch(ioDispatcher) {
            val cached = TeleCache.loadMediaItems(chatKey)
            if (cached != null && generation == loadGeneration && _uiState.value.allItems.isEmpty()) {
                val sorted = cached.sortedByDescending { it.messageId }
                _uiState.update { current ->
                    current.copy(
                        allItems = sorted,
                        visibleItems = applyItemsFilterAndSort(sorted, current.contentFilter, current.contentSort),
                    )
                }
            }
        }

        repository.loadChatMediaPaged(chatId, pageSize, null) { items, nextFromMessageId, error ->
            if (generation != loadGeneration) return@loadChatMediaPaged
            val sorted = items.sortedByDescending { it.messageId }
            _uiState.update { current ->
                current.copy(
                    allItems = sorted,
                    visibleItems = applyItemsFilterAndSort(sorted, current.contentFilter, current.contentSort),
                    isLoading = false,
                    hasMore = nextFromMessageId != 0L,
                    nextFromMessageId = nextFromMessageId,
                )
            }
            error?.let(::sendError)
            if (error == null) {
                saveMediaCache(sorted, chatKey)
            }
        }
    }

    fun loadMoreIfNeeded() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return
        val nextFromMessageId = state.nextFromMessageId
        if (nextFromMessageId == 0L) return

        val generation = loadGeneration
        _uiState.update { it.copy(isLoadingMore = true) }

        if (state.isSavedMessagesSelected) {
            repository.loadLatestMediaPaged(pageSize, nextFromMessageId) { items, nextFromId, error ->
                val current = _uiState.value
                if (generation != loadGeneration || !current.isLoadingMore) return@loadLatestMediaPaged
                handleLoadMore(items, nextFromId, error)
            }
        } else {
            val chatId = state.selectedChatId ?: return
            repository.loadChatMediaPaged(chatId, pageSize, nextFromMessageId) { items, nextFromId, error ->
                val current = _uiState.value
                if (generation != loadGeneration || !current.isLoadingMore) return@loadChatMediaPaged
                handleLoadMore(items, nextFromId, error)
            }
        }
    }

    private fun handleLoadMore(
        items: List<MediaItem>,
        nextFromMessageId: Long,
        error: String?,
    ) {
        _uiState.update { current ->
            val merged =
                (current.allItems + items)
                    .distinctBy { it.stableKey }
                    .sortedByDescending { it.messageId }
            current.copy(
                allItems = merged,
                visibleItems = applyItemsFilterAndSort(merged, current.contentFilter, current.contentSort),
                isLoadingMore = false,
                hasMore = if (error != null) current.hasMore else nextFromMessageId != 0L,
                nextFromMessageId = if (error != null) current.nextFromMessageId else nextFromMessageId,
            )
        }
        error?.let(::sendError)
    }

    fun setContentFilter(filter: ContentFilter) {
        _uiState.update { current ->
            current.copy(
                contentFilter = filter,
                visibleItems = applyItemsFilterAndSort(current.allItems, filter, current.contentSort),
            )
        }
    }

    fun cycleContentSort() {
        _uiState.update { current ->
            val nextSort =
                when (current.contentSort) {
                    ContentSort.Recent -> ContentSort.NameAsc
                    ContentSort.NameAsc -> ContentSort.NameDesc
                    ContentSort.NameDesc -> ContentSort.Recent
                }
            current.copy(
                contentSort = nextSort,
                visibleItems = applyItemsFilterAndSort(current.allItems, current.contentFilter, nextSort),
            )
        }
    }

    fun setChatFilter(filter: ChatFilter) {
        _uiState.update { current ->
            current.copy(
                chatFilter = filter,
                visibleChats = filterChats(current.allChats, filter, current.chatSearchQuery),
            )
        }
    }

    fun setChatSearchQuery(query: String) {
        _uiState.update { current ->
            current.copy(
                chatSearchQuery = query,
                visibleChats = filterChats(current.allChats, current.chatFilter, query),
            )
        }
    }

    fun refreshChats() {
        refreshFolders()
        loadChats()
    }

    fun refreshCacheSize() {
        repository.getCacheSizeBytes { bytes ->
            _uiState.update { it.copy(cacheSizeBytes = bytes) }
        }
    }

    fun clearMediaCache() {
        repository.clearMediaCache { remaining, error ->
            if (error != null) {
                sendMessage(R.string.toast_cache_clear_failed)
            } else {
                _uiState.update { it.copy(cacheSizeBytes = remaining) }
                sendMessage(R.string.toast_cache_cleared)
            }
        }
    }

    fun getStreamUrl(item: MediaItem): String? = repository.getStreamUrl(item)

    fun deleteItem(
        item: MediaItem,
        onResult: (String?) -> Unit,
    ) {
        repository.deleteMessage(item.chatId, item.messageId) { error ->
            if (error == null) {
                _uiState.update { current ->
                    val filtered =
                        current.allItems.filterNot {
                            it.chatId == item.chatId && it.messageId == item.messageId
                        }
                    current.copy(
                        allItems = filtered,
                        visibleItems = applyItemsFilterAndSort(filtered, current.contentFilter, current.contentSort),
                    )
                }
            }
            onResult(error)
        }
    }

    private fun saveMediaCache(
        items: List<MediaItem>,
        chatKey: String,
    ) {
        viewModelScope.launch(ioDispatcher) {
            TeleCache.saveMediaItems(items, chatKey)
        }
    }

    private fun updateSidebarSelection() {
        val selectedId = if (_uiState.value.isSavedMessagesSelected) null else _uiState.value.selectedChatId
        _uiState.update { current ->
            val updatedAll =
                current.allChats.map { chat ->
                    val isSelected = if (selectedId != null) chat.chatId == selectedId else chat.isSavedMessages
                    chat.copy(isSelected = isSelected)
                }
            current.copy(
                allChats = updatedAll,
                visibleChats = filterChats(updatedAll, current.chatFilter, current.chatSearchQuery),
            )
        }
    }

    private fun loadChats(autoSelectFirst: Boolean = false) {
        val generation = ++sidebarGeneration
        val folderId = _uiState.value.selectedFolderId
        val selectedId = if (_uiState.value.isSavedMessagesSelected) null else _uiState.value.selectedChatId
        val favIds = favoritesStore?.getFavoriteIds().orEmpty()

        if (folderId == FAVORITES_FOLDER_ID) {
            val favs =
                favoritesStore?.getFavorites().orEmpty().map { fav ->
                    val isSelected = if (selectedId != null) fav.chatId == selectedId else fav.isSavedMessages
                    fav.copy(isSelected = isSelected, isFavorite = true)
                }
            _uiState.update { current ->
                current.copy(
                    favoriteIds = favIds,
                    allChats = favs,
                    visibleChats = filterChats(favs, current.chatFilter, current.chatSearchQuery),
                    isSidebarLoading = false,
                )
            }
            if (autoSelectFirst) {
                selectFirstVisibleOrClear()
            }
            return
        }

        _uiState.update { it.copy(isSidebarLoading = true) }
        repository.loadChats(CHAT_LIST_LIMIT, folderId, selectedId) { chats, error ->
            if (generation != sidebarGeneration) return@loadChats
            val currentFavIds = favoritesStore?.getFavoriteIds().orEmpty()
            val annotated = chats.map { it.copy(isFavorite = it.chatId in currentFavIds) }
            _uiState.update { current ->
                val all = if (annotated.isEmpty() && error != null) current.allChats else annotated
                current.copy(
                    favoriteIds = currentFavIds,
                    allChats = all,
                    visibleChats = filterChats(all, current.chatFilter, current.chatSearchQuery),
                    isSidebarLoading = false,
                )
            }
            if (error == null && annotated.isNotEmpty() && folderId == null) {
                viewModelScope.launch(ioDispatcher) {
                    TeleCache.saveVideoChats(annotated)
                }
            }
            if (autoSelectFirst) {
                selectFirstVisibleOrClear()
            }
            error?.let(::sendError)
        }
    }

    private fun selectFirstVisibleOrClear() {
        val firstChat = _uiState.value.visibleChats.firstOrNull()
        if (firstChat != null) {
            if (firstChat.isSavedMessages) {
                load()
            } else {
                loadChat(firstChat.chatId, firstChat.title)
            }
        } else {
            _uiState.update {
                it.copy(
                    allItems = emptyList(),
                    visibleItems = emptyList(),
                    isLoading = false,
                )
            }
        }
    }

    private fun filterChats(
        chats: List<VideoChatItem>,
        filter: ChatFilter,
        query: String,
    ): List<VideoChatItem> {
        val q = query.trim().lowercase()
        return chats.filter { chat ->
            val matchesFilter =
                when (filter) {
                    ChatFilter.All -> true
                    ChatFilter.WithVideos -> chat.isSavedMessages || chat.hasVideos
                    ChatFilter.WithLinks -> chat.isSavedMessages || chat.hasLinks
                }
            val matchesQuery = q.isEmpty() || chat.title.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    private fun applyItemsFilterAndSort(
        items: List<MediaItem>,
        filter: ContentFilter,
        sort: ContentSort,
    ): List<MediaItem> {
        val filtered =
            when (filter) {
                ContentFilter.All -> items
                ContentFilter.Videos -> items.filter { it.type == MediaType.Video }
                ContentFilter.Links -> items.filter { it.type == MediaType.Link }
            }
        return when (sort) {
            ContentSort.Recent -> filtered.sortedByDescending { it.messageId }
            ContentSort.NameAsc -> filtered.sortedBy { it.title.lowercase() }
            ContentSort.NameDesc -> filtered.sortedByDescending { it.title.lowercase() }
        }
    }
}
