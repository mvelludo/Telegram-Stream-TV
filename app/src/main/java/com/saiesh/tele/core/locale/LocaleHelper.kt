package com.saiesh.tele.core.locale

import android.content.Context
import android.content.res.Configuration
import com.saiesh.tele.data.store.AppLanguage
import com.saiesh.tele.data.store.AppLocaleStore
import java.util.Locale

object LocaleHelper {
    fun wrapContext(base: Context): Context {
        val selected = AppLocaleStore(base).getLanguage()
        if (selected == AppLanguage.AUTO) {
            return base
        }
        val locale = Locale.forLanguageTag(selected.tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    fun getSelectedLanguage(context: Context): AppLanguage = AppLocaleStore(context).getLanguage()

    fun setSelectedLanguage(
        context: Context,
        language: AppLanguage,
    ) {
        AppLocaleStore(context).setLanguage(language)
    }
}

internal fun resolveLocaleTag(
    savedTag: String?,
    systemTag: String,
): String {
    val language = AppLanguage.fromTag(savedTag)
    return if (language == AppLanguage.AUTO) systemTag else language.tag
}
