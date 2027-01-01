package com.saiesh.tele.data.mapper

import com.saiesh.tele.domain.model.MediaType
import org.drinkless.tdlib.TdApi
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LinkExtractorTest {
    private fun textMsg(
        text: String,
        entities: Array<TdApi.TextEntity> = emptyArray(),
        preview: TdApi.LinkPreview? = null,
    ): TdApi.Message =
        TdApi.Message().apply {
            chatId = 100L
            id = 42L
            date = 1_700_000_000
            content =
                TdApi.MessageText().apply {
                    this.text = TdApi.FormattedText(text, entities)
                    this.linkPreview = preview
                }
        }

    @Test
    fun extractsRawAndEntityUrlsAndDeduplicates() {
        val url = "https://cdn.example.com/watch/stream.m3u8?token=abc"
        val raw = "Film stasera: $url."
        val start = raw.indexOf(url)
        val msg =
            textMsg(
                raw,
                entities = arrayOf(TdApi.TextEntity(start, url.length, TdApi.TextEntityTypeUrl())),
            )

        val links = LinkExtractor.extractLinks(msg)
        assertEquals(1, links.size)
        assertEquals(url, links[0].url)
        assertEquals("cdn.example.com", links[0].host)
        assertEquals("Film stasera", links[0].title)
    }

    @Test
    fun extractsTextUrlEntityAndLinkPreview() {
        val previewUrl = "https://video.example.org/ep1"
        val preview =
            TdApi.LinkPreview().apply {
                url = previewUrl
                title = "Episodio 1"
                description = TdApi.FormattedText("Descrizione", emptyArray())
            }
        val msg =
            textMsg(
                "Guarda qui",
                entities = arrayOf(TdApi.TextEntity(0, 10, TdApi.TextEntityTypeTextUrl("https://other.example.net/stream"))),
                preview = preview,
            )

        val items = LinkExtractor.toMediaItems(msg)
        assertEquals(2, items.size)
        assertEquals(MediaType.Link, items[0].type)
        assertEquals(previewUrl, items[0].externalUrl)
        assertEquals("Episodio 1", items[0].title)
        assertEquals("https://other.example.net/stream", items[1].externalUrl)
        assertTrue(items[0].stableKey != items[1].stableKey)
    }

    @Test
    fun filtersTelegramNoiseDomains() {
        val msg = textMsg("Unisciti a https://t.me/somechannel e https://telegram.org/faq")
        assertTrue(LinkExtractor.extractLinks(msg).isEmpty())
    }

    @Test
    fun normalizesTrailingPunctuationAndRejectsNonHttp() {
        assertEquals("https://example.com/a.mp4", LinkExtractor.normalizeUrl("https://example.com/a.mp4),"))
        assertEquals("https://github.com/user/repo", LinkExtractor.normalizeUrl("https://github.com/user/repo/"))
        assertNull(LinkExtractor.normalizeUrl("ftp://example.com/a.mp4"))
        assertNull(LinkExtractor.normalizeUrl("tg://resolve?domain=bot"))
    }
}
