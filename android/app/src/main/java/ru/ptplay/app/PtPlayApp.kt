package ru.ptplay.app

import android.app.Application

class PtPlayApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        AppLog.i("app start")
    }
}
