package com.saiesh.tele.data.store

import android.content.Context
import com.saiesh.tele.domain.model.VideoChatItem

class FavoritesStore(
    private val store: KeyValueStore,
) {
    constructor(context: Context) : this(SharedPrefsKeyValueStore(context, PREFS_NAME))

    @Volatile private var cached: List<VideoChatItem>? = null

    fun getFavorites(): List<VideoChatItem> {
        cached?.let { return it }
        val loaded = decodeFavoritesJson(store.getString(KEY_ITEMS))
        cached = loaded
        return loaded
    }

    fun getFavoriteIds(): Set<Long> = getFavorites().mapTo(mutableSetOf()) { it.chatId }

    fun isFavorite(chatId: Long): Boolean = getFavorites().any { it.chatId == chatId }

    /**
     * Toggles [chat] in local favorites. Returns `true` if added, `false` if removed.
     */
    @Synchronized
    fun toggleFavorite(chat: VideoChatItem): Boolean {
        val current = getFavorites().toMutableList()
        val existingIndex = current.indexOfFirst { it.chatId == chat.chatId }
        val added: Boolean
        if (existingIndex >= 0) {
            current.removeAt(existingIndex)
            added = false
        } else {
            current.add(
                VideoChatItem(
                    chatId = chat.chatId,
                    title = chat.title,
                    isSavedMessages = chat.isSavedMessages,
                    isSelected = false,
                    hasVideos = chat.hasVideos,
                    hasLinks = chat.hasLinks,
                    lastMessageDate = chat.lastMessageDate,
                    isFavorite = true,
                ),
            )
            added = true
        }
        cached = current.toList()
        store.putString(KEY_ITEMS, encodeFavoritesJson(current))
        return added
    }

    companion object {
        const val PREFS_NAME = "tele_favorites"
        const val KEY_ITEMS = "items_json"
    }
}

internal fun encodeFavoritesJson(items: List<VideoChatItem>): String {
    val sb = StringBuilder("[")
    items.forEachIndexed { idx, item ->
        if (idx > 0) sb.append(',')
        sb.append("{\"chatId\":")
        sb.append(item.chatId)
        sb.append(",\"title\":\"")
        sb.append(escapeJson(item.title))
        sb.append("\",\"isSavedMessages\":")
        sb.append(item.isSavedMessages)
        sb.append('}')
    }
    sb.append(']')
    return sb.toString()
}

internal fun decodeFavoritesJson(raw: String?): List<VideoChatItem> {
    if (raw.isNullOrBlank()) return emptyList()
    val trimmed = raw.trim()
    if (!trimmed.startsWith('[') || !trimmed.endsWith(']')) return emptyList()
    val result = mutableListOf<VideoChatItem>()
    val seen = mutableSetOf<Long>()
    var i = 1
    val end = trimmed.length - 1
    while (i < end) {
        val objStart = trimmed.indexOf('{', i)
        if (objStart < 0 || objStart >= end) break
        val objEnd = findObjectEnd(trimmed, objStart, end) ?: return emptyList()
        val objStr = trimmed.substring(objStart + 1, objEnd)
        val parsed = parseFavoriteObject(objStr)
        if (parsed != null && seen.add(parsed.chatId)) {
            result.add(parsed)
        }
        i = objEnd + 1
    }
    return result
}

private fun findObjectEnd(
    s: String,
    start: Int,
    limit: Int,
): Int? {
    var inString = false
    var escaped = false
    for (idx in (start + 1) until limit) {
        val c = s[idx]
        if (escaped) {
            escaped = false
            continue
        }
        if (inString) {
            when (c) {
                '\\' -> escaped = true
                '"' -> inString = false
            }
        } else {
            when (c) {
                '"' -> inString = true
                '}' -> return idx
            }
        }
    }
    return null
}

private fun parseFavoriteObject(body: String): VideoChatItem? {
    val chatIdMatch = Regex(""""chatId"\s*:\s*(-?\d+)""").find(body) ?: return null
    val chatId = chatIdMatch.groupValues[1].toLongOrNull() ?: return null
    val savedMatch = Regex(""""isSavedMessages"\s*:\s*(true|false)""").find(body)
    val isSaved = savedMatch?.groupValues?.get(1) == "true"
    val titleKey = Regex(""""title"\s*:\s*"""").find(body) ?: return null
    val titleStart = titleKey.range.last + 1
    val title = readJsonString(body, titleStart) ?: return null
    return VideoChatItem(
        chatId = chatId,
        title = title,
        isSavedMessages = isSaved,
        isFavorite = true,
    )
}

private fun escapeJson(value: String): String {
    val sb = StringBuilder(value.length + 8)
    for (ch in value) {
        when (ch) {
            '\\' -> sb.append("\\\\")
            '"' -> sb.append("\\\"")
            '\b' -> sb.append("\\b")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            '\t' -> sb.append("\\t")
            else -> if (ch.code < 0x20) sb.append("\\u%04x".format(ch.code)) else sb.append(ch)
        }
    }
    return sb.toString()
}

private fun readJsonString(
    s: String,
    startIndex: Int,
): String? {
    val sb = StringBuilder()
    var i = startIndex
    while (i < s.length) {
        val c = s[i]
        if (c == '\\') {
            if (i + 1 >= s.length) return null
            val next = s[i + 1]
            when (next) {
                '"' -> sb.append('"')
                '\\' -> sb.append('\\')
                '/' -> sb.append('/')
                'b' -> sb.append('\b')
                'n' -> sb.append('\n')
                'r' -> sb.append('\r')
                't' -> sb.append('\t')
                'u' -> {
                    if (i + 5 >= s.length) return null
                    val hex = s.substring(i + 2, i + 6)
                    val code = hex.toIntOrNull(16) ?: return null
                    sb.append(code.toChar())
                    i += 4
                }
                else -> sb.append(next)
            }
            i += 2
        } else if (c == '"') {
            return sb.toString()
        } else {
            sb.append(c)
            i++
        }
    }
    return null
}
