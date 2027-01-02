package com.saiesh.tele.core.locale

import com.saiesh.tele.data.store.AppLanguage
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class LocaleHelperTest {
    @Test
    fun parsesLanguageTagsWithAutoFallback() {
        assertEquals(AppLanguage.AUTO, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.AUTO, AppLanguage.fromTag("xx"))
        assertEquals(AppLanguage.ITALIAN, AppLanguage.fromTag("IT"))
        assertEquals(AppLanguage.SPANISH, AppLanguage.fromTag("es"))
        assertEquals(AppLanguage.FRENCH, AppLanguage.fromTag(" fr "))
        assertEquals(AppLanguage.GERMAN, AppLanguage.fromTag("de"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en"))
    }

    @Test
    fun resolvesAutoToSystemTag() {
        assertEquals("it", resolveLocaleTag("auto", "it"))
        assertEquals("fr", resolveLocaleTag(null, "fr"))
        assertEquals("es", resolveLocaleTag("es", "en"))
    }
}
