package com.saiesh.tele.data.mapper

import com.saiesh.tele.domain.model.MediaItem
import com.saiesh.tele.domain.model.MediaType
import org.drinkless.tdlib.TdApi

object MediaMapper {
    fun mapMessage(message: TdApi.Message): MediaItem? = mapVideoItem(message) ?: LinkExtractor.toMediaItems(message).firstOrNull()

    fun mapMessageAll(message: TdApi.Message): List<MediaItem> {
        val out = mutableListOf<MediaItem>()
        mapVideoItem(message)?.let(out::add)
        out.addAll(LinkExtractor.toMediaItems(message))
        return out
    }

    private fun mapVideoItem(message: TdApi.Message): MediaItem? =
        when (val content = message.content) {
            is TdApi.MessageVideo -> {
                val video = content.video
                val title =
                    content.caption?.text?.takeIf { it.isNotBlank() }
                        ?: video?.fileName?.takeIf { it.isNotBlank() }
                        ?: "Video"
                val file = video?.video
                val thumb = video?.thumbnail
                MediaItem(
                    chatId = message.chatId,
                    messageId = message.id,
                    date = message.date,
                    type = MediaType.Video,
                    title = title,
                    fileId = file?.id,
                    thumbnailFileId = thumb?.file?.id,
                    miniThumbnailBytes = video?.minithumbnail?.data,
                    thumbnailWidth = thumb?.width ?: 0,
                    thumbnailHeight = thumb?.height ?: 0,
                    durationSeconds = video?.duration ?: 0,
                    fileSizeBytes = file?.size ?: 0,
                    mimeType = video?.mimeType?.takeIf { it.isNotBlank() } ?: "video/mp4",
                )
            }

            is TdApi.MessageVideoNote -> {
                val videoNote = content.videoNote
                val file = videoNote?.video
                val thumb = videoNote?.thumbnail
                MediaItem(
                    chatId = message.chatId,
                    messageId = message.id,
                    date = message.date,
                    type = MediaType.Video,
                    title = "Video Note",
                    fileId = file?.id,
                    thumbnailFileId = thumb?.file?.id,
                    miniThumbnailBytes = videoNote?.minithumbnail?.data,
                    thumbnailWidth = thumb?.width ?: 0,
                    thumbnailHeight = thumb?.height ?: 0,
                    durationSeconds = videoNote?.duration ?: 0,
                    fileSizeBytes = file?.size ?: 0,
                    mimeType = "video/mp4",
                )
            }

            is TdApi.MessageDocument -> {
                val document = content.document
                if (!isVideoDocument(document)) return null
                val title = document?.fileName?.takeIf { it.isNotBlank() } ?: "Video"
                val file = document?.document
                val thumb = document?.thumbnail
                MediaItem(
                    chatId = message.chatId,
                    messageId = message.id,
                    date = message.date,
                    type = MediaType.Video,
                    title = title,
                    fileId = file?.id,
                    thumbnailFileId = thumb?.file?.id,
                    miniThumbnailBytes = document?.minithumbnail?.data,
                    thumbnailWidth = thumb?.width ?: 0,
                    thumbnailHeight = thumb?.height ?: 0,
                    durationSeconds = 0,
                    fileSizeBytes = file?.size ?: 0,
                    mimeType = document?.mimeType?.takeIf { it.isNotBlank() } ?: "video/*",
                )
            }

            is TdApi.MessageAnimation -> {
                val animation = content.animation
                val file = animation?.animation
                val thumb = animation?.thumbnail
                val title =
                    content.caption?.text?.takeIf { it.isNotBlank() }
                        ?: animation?.fileName?.takeIf { it.isNotBlank() }
                        ?: "Animation"
                MediaItem(
                    chatId = message.chatId,
                    messageId = message.id,
                    date = message.date,
                    type = MediaType.Video,
                    title = title,
                    fileId = file?.id,
                    thumbnailFileId = thumb?.file?.id,
                    miniThumbnailBytes = animation?.minithumbnail?.data,
                    thumbnailWidth = thumb?.width ?: 0,
                    thumbnailHeight = thumb?.height ?: 0,
                    durationSeconds = animation?.duration ?: 0,
                    fileSizeBytes = file?.size ?: 0,
                    mimeType = animation?.mimeType?.takeIf { it.isNotBlank() } ?: "video/mp4",
                )
            }

            else -> {
                null
            }
        }

    fun isMessageVideoType(message: TdApi.Message): Boolean =
        when (message.content) {
            is TdApi.MessageVideo,
            is TdApi.MessageVideoNote,
            is TdApi.MessageAnimation,
            -> true

            is TdApi.MessageDocument -> isVideoDocument((message.content as TdApi.MessageDocument).document)

            else -> false
        }

    fun isMessageLinkType(message: TdApi.Message): Boolean = LinkExtractor.extractLinks(message).isNotEmpty()

    private val VIDEO_EXTENSIONS =
        setOf(
            ".mkv",
            ".mp4",
            ".mov",
            ".webm",
            ".avi",
            ".m4v",
            ".mpeg",
            ".mpg",
            ".wmv",
            ".flv",
            ".3gp",
            ".3g2",
            ".ts",
            ".m2ts",
            ".mxf",
            ".f4v",
            ".vob",
            ".ogv",
            ".rm",
            ".rmvb",
        )

    private fun isVideoDocument(document: TdApi.Document?): Boolean {
        val mime =
            document
                ?.mimeType
                ?.lowercase()
                ?.trim()
                .orEmpty()
        val fileName =
            document
                ?.fileName
                ?.lowercase()
                ?.trim()
                .orEmpty()
        return mime.startsWith("video/") || VIDEO_EXTENSIONS.any { fileName.endsWith(it) }
    }
}
