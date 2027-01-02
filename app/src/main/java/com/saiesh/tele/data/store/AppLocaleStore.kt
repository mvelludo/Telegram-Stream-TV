package com.saiesh.tele.data.store

import android.content.Context
import androidx.core.content.edit

enum class AppLanguage(
    val tag: String,
) {
    AUTO("auto"),
    ENGLISH("en"),
    ITALIAN("it"),
    SPANISH("es"),
    FRENCH("fr"),
    GERMAN("de"),
    ;

    companion object {
        fun fromTag(tag: String?): AppLanguage = entries.firstOrNull { it.tag.equals(tag?.trim(), ignoreCase = true) } ?: AUTO
    }
}

interface KeyValueStore {
    fun getString(key: String): String?

    fun putString(
        key: String,
        value: String,
    )
}

class SharedPrefsKeyValueStore(
    context: Context,
    prefsName: String,
) : KeyValueStore {
    private val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(
        key: String,
        value: String,
    ) {
        prefs.edit { putString(key, value) }
    }
}

class AppLocaleStore(
    private val store: KeyValueStore,
) {
    constructor(context: Context) : this(SharedPrefsKeyValueStore(context, PREFS_NAME))

    fun getLanguage(): AppLanguage = AppLanguage.fromTag(store.getString(KEY_LANGUAGE))

    fun setLanguage(language: AppLanguage) {
        store.putString(KEY_LANGUAGE, language.tag)
    }

    companion object {
        const val PREFS_NAME = "tele_locale_prefs"
        const val KEY_LANGUAGE = "app_language"
    }
}
