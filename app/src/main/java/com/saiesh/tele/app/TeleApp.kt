package com.saiesh.tele.app

import android.app.Application
import android.content.Context
import com.saiesh.tele.core.cache.TeleCache
import com.saiesh.tele.core.locale.LocaleHelper

class TeleApp : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(base))
    }

    override fun onCreate() {
        super.onCreate()
        System.loadLibrary("tdjni")
        TeleCache.init(this)
    }
}
