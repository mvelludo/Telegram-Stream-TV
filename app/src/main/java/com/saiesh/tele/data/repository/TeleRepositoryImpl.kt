package com.saiesh.tele.data.repository

import com.saiesh.tele.core.cache.TeleCache
import com.saiesh.tele.core.stream.TdLibStreamServer
import com.saiesh.tele.data.mapper.MediaMapper
import com.saiesh.tele.data.tdlib.CHAT_LIST_LIMIT
import com.saiesh.tele.data.tdlib.HISTORY_PAGE_SIZE
import com.saiesh.tele.data.tdlib.MAX_MEDIA_CACHE_BYTES
import com.saiesh.tele.data.tdlib.SEARCH_LIMIT_PER_FILTER
import com.saiesh.tele.data.tdlib.TdLibChatSource
import com.saiesh.tele.data.tdlib.TdLibFileSource
import com.saiesh.tele.data.tdlib.TdLibMediaSource
import com.saiesh.tele.data.tdlib.TdLibMessageSource
import com.saiesh.tele.domain.model.ALL_FOLDERS_TITLE
import com.saiesh.tele.domain.model.ChatFolderItem
import com.saiesh.tele.domain.model.FAVORITES_FOLDER_ID
import com.saiesh.tele.domain.model.MediaItem
import com.saiesh.tele.domain.model.MediaType
import com.saiesh.tele.domain.model.SAVED_MESSAGES_TITLE
import com.saiesh.tele.domain.model.VideoChatItem
import com.saiesh.tele.domain.repository.TeleRepository
import org.drinkless.tdlib.TdApi
import java.util.concurrent.atomic.AtomicInteger

class TeleRepositoryImpl(
    private val chatSource: TdLibChatSource = TdLibChatSource(),
    private val mediaSource: TdLibMediaSource = TdLibMediaSource(),
    private val fileSource: TdLibFileSource = TdLibFileSource(),
    private val messageSource: TdLibMessageSource = TdLibMessageSource(),
    private val streamServer: TdLibStreamServer = TdLibStreamServer.shared,
) : TeleRepository {
    override fun getCachedSavedMessagesChatId(): Long? = chatSource.getCachedSavedMessagesChatId()

    override fun getChatFolders(selectedFolderId: Int?): List<ChatFolderItem> {
        val result =
            mutableListOf(
                ChatFolderItem(id = null, title = ALL_FOLDERS_TITLE, isAll = true, isSelected = selectedFolderId == null),
                ChatFolderItem(id = FAVORITES_FOLDER_ID, title = "Favorites", isAll = false, isFavorites = true, isSelected = selectedFolderId == FAVORITES_FOLDER_ID),
            )
        for (info in chatSource.getChatFolders()) {
            val title = info.name?.text?.text?.takeIf { it.isNotBlank() } ?: continue
            result.add(
                ChatFolderItem(
                    id = info.id,
                    title = title,
                    isAll = false,
                    isSelected = selectedFolderId == info.id,
                ),
            )
        }
        return result
    }

    override fun loadChats(
        limit: Int,
        folderId: Int?,
        selectedChatId: Long?,
        onResult: (List<VideoChatItem>, String?) -> Unit,
    ) {
        chatSource.resolveSavedMessagesChat { savedChatId, error ->
            if (savedChatId == null) {
                onResult(emptyList(), error ?: "Saved Messages unavailable")
                return@resolveSavedMessagesChat
            }

            val chatList: TdApi.ChatList =
                if (folderId != null) TdApi.ChatListFolder(folderId) else TdApi.ChatListMain()
            val videoFilters =
                listOf(
                    TdApi.SearchMessagesFilterVideo(),
                    TdApi.SearchMessagesFilterVideoNote(),
                    TdApi.SearchMessagesFilterAnimation(),
                    TdApi.SearchMessagesFilterDocument(),
                )
            val totalSearches = videoFilters.size + 1
            val searchPending = AtomicInteger(totalSearches)
            val lock = Any()
            val videoChatIds = mutableSetOf<Long>()
            val linkChatIds = mutableSetOf<Long>()
            var firstError: String? = null

            fun afterSearches() {
                val searchError = firstError
                val fetchLimit = limit.coerceAtLeast(CHAT_LIST_LIMIT)
                chatSource.getChatsInOrder(fetchLimit, chatList) { orderedIds, chatsError ->
                    val chatIdsToFetch = LinkedHashSet<Long>()
                    if (folderId == null) {
                        chatIdsToFetch.add(savedChatId)
                    }
                    for (id in orderedIds) {
                        chatIdsToFetch.add(id)
                    }
                    if (folderId == null) {
                        // Include chats returned by searches even if outside initial GetChats window.
                        synchronized(lock) {
                            chatIdsToFetch.addAll(videoChatIds)
                            chatIdsToFetch.addAll(linkChatIds)
                        }
                    }
                    val orderedList = chatIdsToFetch.toList().take(fetchLimit)
                    if (orderedList.isEmpty()) {
                        onResult(emptyList(), chatsError ?: searchError)
                        return@getChatsInOrder
                    }
                    fetchChatItems(
                        chatIds = orderedList,
                        savedChatId = savedChatId,
                        selectedChatId = selectedChatId,
                        videoChatIds = synchronized(lock) { videoChatIds.toSet() },
                        linkChatIds = synchronized(lock) { linkChatIds.toSet() },
                        fallbackError = chatsError ?: searchError,
                        onResult = onResult,
                    )
                }
            }

            for (filter in videoFilters) {
                chatSource.searchMessagesAcrossChats(chatList, filter, SEARCH_LIMIT_PER_FILTER) { messages, err ->
                    synchronized(lock) {
                        if (err != null && firstError == null) firstError = err
                        for (msg in messages) {
                            if (MediaMapper.isMessageVideoType(msg)) {
                                videoChatIds.add(msg.chatId)
                            }
                        }
                        if (searchPending.decrementAndGet() == 0) afterSearches()
                    }
                }
            }

            chatSource.searchMessagesAcrossChats(chatList, TdApi.SearchMessagesFilterUrl(), SEARCH_LIMIT_PER_FILTER) { messages, err ->
                synchronized(lock) {
                    if (err != null && firstError == null) firstError = err
                    for (msg in messages) {
                        if (MediaMapper.isMessageLinkType(msg)) {
                            linkChatIds.add(msg.chatId)
                        }
                    }
                    if (searchPending.decrementAndGet() == 0) afterSearches()
                }
            }
        }
    }

    private fun fetchChatItems(
        chatIds: List<Long>,
        savedChatId: Long,
        selectedChatId: Long?,
        videoChatIds: Set<Long>,
        linkChatIds: Set<Long>,
        fallbackError: String?,
        onResult: (List<VideoChatItem>, String?) -> Unit,
    ) {
        val lock = Any()
        val chatMap = HashMap<Long, VideoChatItem>(chatIds.size)
        val pendingTitles = HashMap<Long, String>()
        val pending = AtomicInteger(chatIds.size)

        fun finish() {
            val snapshot =
                synchronized(lock) {
                    if (pendingTitles.isNotEmpty()) {
                        TeleCache.saveChatTitles(pendingTitles.toMap())
                        pendingTitles.clear()
                    }
                    chatIds.mapNotNull { chatMap[it] }
                }
            onResult(snapshot, if (snapshot.isEmpty()) fallbackError else null)
        }

        for (chatId in chatIds) {
            val isSaved = chatId == savedChatId
            val isSelected = if (isSaved) selectedChatId == null || selectedChatId == savedChatId else chatId == selectedChatId
            val hasVideos = chatId in videoChatIds
            val hasLinks = chatId in linkChatIds

            if (isSaved) {
                synchronized(lock) {
                    chatMap[chatId] =
                        VideoChatItem(
                            chatId = chatId,
                            title = SAVED_MESSAGES_TITLE,
                            isSavedMessages = true,
                            isSelected = isSelected,
                            hasVideos = hasVideos,
                            hasLinks = hasLinks,
                        )
                }
                if (pending.decrementAndGet() == 0) finish()
                continue
            }

            val cachedTitle = TeleCache.loadChatTitle(chatId)
            if (cachedTitle != null) {
                synchronized(lock) {
                    chatMap[chatId] =
                        VideoChatItem(
                            chatId = chatId,
                            title = cachedTitle,
                            isSavedMessages = false,
                            isSelected = isSelected,
                            hasVideos = hasVideos,
                            hasLinks = hasLinks,
                        )
                }
                if (pending.decrementAndGet() == 0) finish()
                continue
            }

            chatSource.getChat(chatId) { chat, _ ->
                synchronized(lock) {
                    val title = chat?.title?.takeIf { it.isNotBlank() } ?: "Chat"
                    if (chat != null && !chat.title.isNullOrBlank()) {
                        pendingTitles[chatId] = title
                    }
                    chatMap[chatId] =
                        VideoChatItem(
                            chatId = chatId,
                            title = title,
                            isSavedMessages = false,
                            isSelected = isSelected,
                            hasVideos = hasVideos,
                            hasLinks = hasLinks,
                            lastMessageDate = chat?.lastMessage?.date ?: 0,
                        )
                    if (pending.decrementAndGet() == 0) finish()
                }
            }
        }
    }

    override fun loadLatestMediaPaged(
        limit: Int,
        fromMessageId: Long?,
        onResult: (List<MediaItem>, Long, String?) -> Unit,
    ) {
        chatSource.resolveSavedMessagesChat { savedChatId, error ->
            if (savedChatId == null) {
                onResult(emptyList(), 0L, error ?: "Saved Messages unavailable")
                return@resolveSavedMessagesChat
            }
            loadMediaInChat(savedChatId, limit, fromMessageId, onResult)
        }
    }

    override fun loadChatMediaPaged(
        chatId: Long,
        limit: Int,
        fromMessageId: Long?,
        onResult: (List<MediaItem>, Long, String?) -> Unit,
    ) {
        loadMediaInChat(chatId, limit, fromMessageId, onResult)
    }

    private fun loadMediaInChat(
        chatId: Long,
        limit: Int,
        fromMessageId: Long?,
        onResult: (List<MediaItem>, Long, String?) -> Unit,
    ) {
        if (fromMessageId != null && fromMessageId != 0L) {
            loadMediaPageViaHistory(chatId, fromMessageId, limit, mutableListOf(), fromMessageId, onResult)
            return
        }

        val filters =
            listOf(
                TdApi.SearchMessagesFilterVideo(),
                TdApi.SearchMessagesFilterVideoNote(),
                TdApi.SearchMessagesFilterAnimation(),
                TdApi.SearchMessagesFilterDocument(),
                TdApi.SearchMessagesFilterUrl(),
            )
        val pending = AtomicInteger(filters.size)
        val lock = Any()
        val collected = mutableListOf<MediaItem>()
        var firstError: String? = null
        var hasMoreSignal = false

        for (filter in filters) {
            mediaSource.searchChatMessages(chatId, filter, limit * 3, null) { messages, nextFromMessageId, error ->
                synchronized(lock) {
                    if (error != null && firstError == null) firstError = error
                    if (nextFromMessageId != 0L) hasMoreSignal = true
                    for (msg in messages) {
                        for (item in MediaMapper.mapMessageAll(msg)) {
                            if (item.type == MediaType.Video || item.type == MediaType.Link) {
                                collected.add(item)
                            }
                        }
                    }
                    if (pending.decrementAndGet() == 0) {
                        if (collected.isEmpty() && firstError != null) {
                            onResult(emptyList(), 0L, firstError)
                        } else {
                            val (page, nextId) = mergeInitialPage(collected, limit, hasMoreSignal)
                            onResult(page, nextId, null)
                        }
                    }
                }
            }
        }
    }

    private fun loadMediaPageViaHistory(
        chatId: Long,
        fromId: Long,
        limit: Int,
        accumulated: MutableList<MediaItem>,
        lastBatchLastId: Long,
        onResult: (List<MediaItem>, Long, String?) -> Unit,
    ) {
        mediaSource.getChatHistory(chatId, fromId, HISTORY_PAGE_SIZE) { messages, error ->
            if (error != null) {
                if (accumulated.isEmpty()) {
                    onResult(emptyList(), 0L, error)
                } else {
                    onResult(accumulated.take(limit), lastBatchLastId, error)
                }
                return@getChatHistory
            }
            val batchIds = messages.map { it.id }
            val trimmed =
                if (messages.firstOrNull()?.id == fromId) {
                    messages.drop(1)
                } else {
                    messages
                }
            val seen = accumulated.mapTo(mutableSetOf()) { it.stableKey }
            for (msg in trimmed) {
                for (item in MediaMapper.mapMessageAll(msg)) {
                    if ((item.type == MediaType.Video || item.type == MediaType.Link) && seen.add(item.stableKey)) {
                        accumulated.add(item)
                    }
                }
            }
            if (accumulated.size >= limit) {
                onResult(accumulated.take(limit), accumulated[limit - 1].messageId, null)
                return@getChatHistory
            }
            val nextCursor = nextHistoryCursor(batchIds, fromId)
            if (nextCursor == null || messages.size < HISTORY_PAGE_SIZE) {
                onResult(accumulated, 0L, null)
                return@getChatHistory
            }
            loadMediaPageViaHistory(chatId, nextCursor, limit, accumulated, nextCursor, onResult)
        }
    }

    override fun deleteMessage(
        chatId: Long,
        messageId: Long,
        onResult: (String?) -> Unit,
    ) {
        messageSource.deleteMessages(chatId, longArrayOf(messageId), onResult)
    }

    override fun fetchThumbnailPath(
        fileId: Int,
        onResult: (String?) -> Unit,
    ) {
        fileSource.downloadThumbnail(fileId, onResult)
    }

    override fun getStreamUrl(item: MediaItem): String? {
        val fileId = item.fileId ?: return null
        if (fileId <= 0) return null
        streamServer.enforceCacheLimit(MAX_MEDIA_CACHE_BYTES)
        return streamServer.buildStreamUrl(fileId, item.mimeType, item.title)
    }

    override fun getCacheSizeBytes(onResult: (Long) -> Unit) {
        streamServer.getCacheSizeBytes(onResult)
    }

    override fun clearMediaCache(onResult: (Long, String?) -> Unit) {
        streamServer.clearMediaCache(onResult)
    }

    override fun enforceCacheLimit(maxBytes: Long) {
        streamServer.enforceCacheLimit(maxBytes)
    }

    override fun shutdown() {
        fileSource.shutdown()
        // Keep the shared stream server alive across Activity/ViewModel recreations so external players keep streaming.
    }
}
