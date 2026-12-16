package com.flyntro.app

import android.app.Application

class FlyntroApp : Application() {
    override fun onCreate() { super.onCreate(); I18n.init(this) }   // the app language, before any screen or the push service
}
