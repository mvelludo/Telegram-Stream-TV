package com.saiesh.tele.data.store

import com.saiesh.tele.domain.model.VideoChatItem
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FavoritesStoreTest {
    private class InMemoryKeyValueStore : KeyValueStore {
        private val map = mutableMapOf<String, String>()

        override fun getString(key: String): String? = map[key]

        override fun putString(
            key: String,
            value: String,
        ) {
            map[key] = value
        }
    }

    @Test
    fun encodesAndDecodesSpecialCharactersAndUnicode() {
        val original =
            listOf(
                VideoChatItem(chatId = -1001234567890L, title = "Serie \"HD\" \\ 4K 🎬", isSavedMessages = false, isFavorite = true),
                VideoChatItem(chatId = 42L, title = "Saved Messages", isSavedMessages = true, isFavorite = true),
            )
        val json = encodeFavoritesJson(original)
        val decoded = decodeFavoritesJson(json)
        assertEquals(2, decoded.size)
        assertEquals(-1001234567890L, decoded[0].chatId)
        assertEquals("Serie \"HD\" \\ 4K 🎬", decoded[0].title)
        assertFalse(decoded[0].isSavedMessages)
        assertTrue(decoded[0].isFavorite)
        assertEquals(42L, decoded[1].chatId)
        assertTrue(decoded[1].isSavedMessages)
    }

    @Test
    fun toggleAddsRemovesAndPersistsAcrossInstances() {
        val backing = InMemoryKeyValueStore()
        val store1 = FavoritesStore(backing)
        val chat = VideoChatItem(chatId = -10099L, title = "Movies", isSavedMessages = false)

        assertTrue(store1.toggleFavorite(chat))
        assertTrue(store1.isFavorite(-10099L))
        assertEquals(setOf(-10099L), store1.getFavoriteIds())

        val store2 = FavoritesStore(backing)
        assertEquals(1, store2.getFavorites().size)
        assertEquals("Movies", store2.getFavorites()[0].title)

        assertFalse(store2.toggleFavorite(chat))
        assertTrue(store2.getFavorites().isEmpty())
    }

    @Test
    fun malformedJsonReturnsEmptyListSafely() {
        assertTrue(decodeFavoritesJson("not json").isEmpty())
        assertTrue(decodeFavoritesJson("[{\"chatId\":").isEmpty())
        assertTrue(decodeFavoritesJson("").isEmpty())
        assertTrue(decodeFavoritesJson(null).isEmpty())
    }
}
