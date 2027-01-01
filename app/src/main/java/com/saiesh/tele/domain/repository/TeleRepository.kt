package com.saiesh.tele.domain.repository

import com.saiesh.tele.domain.model.ChatFolderItem
import com.saiesh.tele.domain.model.MediaItem
import com.saiesh.tele.domain.model.VideoChatItem

interface TeleRepository {
    fun getCachedSavedMessagesChatId(): Long?

    fun getChatFolders(selectedFolderId: Int?): List<ChatFolderItem>

    fun loadChats(
        limit: Int,
        folderId: Int?,
        selectedChatId: Long?,
        onResult: (List<VideoChatItem>, String?) -> Unit,
    )

    fun loadLatestMediaPaged(
        limit: Int,
        fromMessageId: Long?,
        onResult: (List<MediaItem>, Long, String?) -> Unit,
    )

    fun loadChatMediaPaged(
        chatId: Long,
        limit: Int,
        fromMessageId: Long?,
        onResult: (List<MediaItem>, Long, String?) -> Unit,
    )

    fun deleteMessage(
        chatId: Long,
        messageId: Long,
        onResult: (String?) -> Unit,
    )

    fun fetchThumbnailPath(
        fileId: Int,
        onResult: (String?) -> Unit,
    )

    fun getStreamUrl(item: MediaItem): String?

    fun getCacheSizeBytes(onResult: (Long) -> Unit)

    fun clearMediaCache(onResult: (Long, String?) -> Unit)

    fun enforceCacheLimit(maxBytes: Long)

    fun shutdown()
}
