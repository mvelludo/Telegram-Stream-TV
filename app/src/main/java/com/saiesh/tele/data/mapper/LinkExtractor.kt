package com.saiesh.tele.data.mapper

import com.saiesh.tele.domain.model.MediaItem
import com.saiesh.tele.domain.model.MediaType
import org.drinkless.tdlib.TdApi
import java.net.URI

private val RAW_URL_REGEX = Regex("""https?://[^\s<>"'`]+""", RegexOption.IGNORE_CASE)
private val TRAILING_PUNCTUATION = charArrayOf('.', ',', ';', ':', ')', ']', '}', '!', '?', '"', '\'')

private val NOISE_HOSTS =
    setOf(
        "t.me",
        "telegram.me",
        "telegram.org",
        "telegra.ph",
    )

data class ExtractedLink(
    val url: String,
    val title: String,
    val host: String,
    val thumbnailFileId: Int? = null,
    val miniThumbnailBytes: ByteArray? = null,
    val thumbnailWidth: Int = 0,
    val thumbnailHeight: Int = 0,
    val durationSeconds: Int = 0,
)

object LinkExtractor {
    fun extractLinks(message: TdApi.Message): List<ExtractedLink> {
        val text: TdApi.FormattedText?
        val preview: TdApi.LinkPreview?
        when (val content = message.content) {
            is TdApi.MessageText -> {
                text = content.text
                preview = content.linkPreview
            }

            is TdApi.MessagePhoto -> {
                text = content.caption
                preview = null
            }

            is TdApi.MessageVideo -> {
                text = content.caption
                preview = null
            }

            is TdApi.MessageDocument -> {
                text = content.caption
                preview = null
            }

            is TdApi.MessageAnimation -> {
                text = content.caption
                preview = null
            }

            else -> {
                return emptyList()
            }
        }
        return extractFromFormattedText(text, preview)
    }

    fun toMediaItems(message: TdApi.Message): List<MediaItem> =
        extractLinks(message).map { link ->
            MediaItem(
                chatId = message.chatId,
                messageId = message.id,
                date = message.date,
                type = MediaType.Link,
                title = link.title,
                fileId = null,
                thumbnailFileId = link.thumbnailFileId,
                miniThumbnailBytes = link.miniThumbnailBytes,
                thumbnailWidth = link.thumbnailWidth,
                thumbnailHeight = link.thumbnailHeight,
                durationSeconds = link.durationSeconds,
                fileSizeBytes = 0L,
                externalUrl = link.url,
                subtitle = link.host,
                mimeType = guessMimeType(link.url),
            )
        }

    fun extractFromFormattedText(
        formattedText: TdApi.FormattedText?,
        preview: TdApi.LinkPreview? = null,
    ): List<ExtractedLink> {
        val rawText = formattedText?.text.orEmpty()
        val entities = formattedText?.entities.orEmpty()
        val ordered = LinkedHashMap<String, ExtractedLink>()

        val previewUrl = preview?.url?.let(::normalizeUrl)
        if (previewUrl != null && !isNoiseUrl(previewUrl)) {
            val host = extractHost(previewUrl)
            val thumb = extractPreviewThumbnail(preview)
            val title =
                preview.title?.takeIf { it.isNotBlank() }
                    ?: preview.description?.text?.let { firstCleanLine(it, previewUrl) }
                    ?: firstCleanLine(rawText, previewUrl)
                    ?: fallbackTitle(previewUrl, host)
            ordered[previewUrl] =
                ExtractedLink(
                    url = previewUrl,
                    title = title,
                    host = host,
                    thumbnailFileId = thumb.fileId,
                    miniThumbnailBytes = thumb.miniBytes,
                    thumbnailWidth = thumb.width,
                    thumbnailHeight = thumb.height,
                    durationSeconds = thumb.durationSeconds,
                )
        }

        for (entity in entities) {
            val rawUrl =
                when (val type = entity.type) {
                    is TdApi.TextEntityTypeTextUrl -> {
                        type.url
                    }

                    is TdApi.TextEntityTypeUrl -> {
                        val start = entity.offset.coerceIn(0, rawText.length)
                        val end = (entity.offset + entity.length).coerceIn(start, rawText.length)
                        rawText.substring(start, end)
                    }

                    else -> {
                        null
                    }
                } ?: continue
            addCandidate(ordered, rawUrl, rawText)
        }

        for (match in RAW_URL_REGEX.findAll(rawText)) {
            addCandidate(ordered, match.value, rawText)
        }

        return ordered.values.toList()
    }

    private fun addCandidate(
        ordered: LinkedHashMap<String, ExtractedLink>,
        rawUrl: String,
        messageText: String,
    ) {
        val normalized = normalizeUrl(rawUrl) ?: return
        if (isNoiseUrl(normalized) || ordered.containsKey(normalized)) return
        val host = extractHost(normalized)
        val title = firstCleanLine(messageText, normalized) ?: fallbackTitle(normalized, host)
        ordered[normalized] =
            ExtractedLink(
                url = normalized,
                title = title,
                host = host,
            )
    }

    internal fun normalizeUrl(raw: String): String? {
        var cleaned = raw.trim()
        while (cleaned.isNotEmpty() && cleaned.last() in TRAILING_PUNCTUATION) {
            cleaned = cleaned.dropLast(1)
        }
        if (cleaned.isBlank()) return null
        val uri = runCatching { URI(cleaned) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (uri.host.isNullOrBlank()) return null
        if (uri.rawQuery.isNullOrEmpty() && uri.rawFragment.isNullOrEmpty() && uri.rawPath.length > 1 && cleaned.endsWith("/")) {
            cleaned = cleaned.dropLast(1)
        }
        return cleaned
    }

    internal fun isNoiseUrl(url: String): Boolean {
        val host = extractHost(url).lowercase().removePrefix("www.")
        return NOISE_HOSTS.any { noise -> host == noise || host.endsWith(".$noise") }
    }

    private fun extractHost(url: String): String =
        runCatching { URI(url).host?.removePrefix("www.") }.getOrNull()?.takeIf { it.isNotBlank() } ?: "link"

    private fun firstCleanLine(
        text: String,
        urlToStrip: String,
    ): String? =
        text
            .lineSequence()
            .map { line -> line.replace(urlToStrip, "").trim().trimEnd { it.isWhitespace() || it in TRAILING_PUNCTUATION } }
            .firstOrNull { it.isNotBlank() && !it.startsWith("http://", ignoreCase = true) && !it.startsWith("https://", ignoreCase = true) }
            ?.take(80)

    private fun fallbackTitle(
        url: String,
        host: String,
    ): String {
        val segment =
            runCatching { URI(url).path }
                .getOrNull()
                ?.trim('/')
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotBlank() }
        return if (segment != null) "$host — ${segment.take(48)}" else host
    }

    private fun guessMimeType(url: String): String? {
        val lower = url.substringBefore('?').substringBefore('#').lowercase()
        return when {
            lower.endsWith(".m3u8") -> "application/x-mpegURL"
            lower.endsWith(".mpd") -> "application/dash+xml"
            lower.endsWith(".mp4") -> "video/mp4"
            lower.endsWith(".mkv") -> "video/x-matroska"
            lower.endsWith(".webm") -> "video/webm"
            lower.endsWith(".mov") -> "video/quicktime"
            lower.endsWith(".ts") -> "video/mp2t"
            else -> null
        }
    }

    private data class PreviewThumb(
        val fileId: Int? = null,
        val miniBytes: ByteArray? = null,
        val width: Int = 0,
        val height: Int = 0,
        val durationSeconds: Int = 0,
    )

    private fun extractPreviewThumbnail(preview: TdApi.LinkPreview): PreviewThumb {
        return when (val type = preview.type) {
            is TdApi.LinkPreviewTypeVideo -> {
                val thumb = type.video?.thumbnail
                val coverSize = type.cover?.sizes?.lastOrNull()
                PreviewThumb(
                    fileId = thumb?.file?.id ?: coverSize?.photo?.id,
                    miniBytes = type.video?.minithumbnail?.data ?: type.cover?.minithumbnail?.data,
                    width = thumb?.width ?: coverSize?.width ?: 0,
                    height = thumb?.height ?: coverSize?.height ?: 0,
                    durationSeconds = type.video?.duration ?: 0,
                )
            }

            is TdApi.LinkPreviewTypePhoto -> {
                val size = type.photo?.sizes?.lastOrNull()
                PreviewThumb(
                    fileId = size?.photo?.id,
                    miniBytes = type.photo?.minithumbnail?.data,
                    width = size?.width ?: 0,
                    height = size?.height ?: 0,
                )
            }

            is TdApi.LinkPreviewTypeArticle -> {
                val size = type.photo?.sizes?.lastOrNull()
                PreviewThumb(
                    fileId = size?.photo?.id,
                    miniBytes = type.photo?.minithumbnail?.data,
                    width = size?.width ?: 0,
                    height = size?.height ?: 0,
                )
            }

            else -> {
                PreviewThumb()
            }
        }
    }
}
