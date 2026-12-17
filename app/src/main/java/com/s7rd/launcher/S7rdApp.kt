package com.s7rd.launcher

import android.app.Application

class S7rdApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PcLink.init(this)
        Widgets.init(this)
        WallpaperChanger.registerUnlock(this)
        WallpaperChanger.schedule(this)
    }
}
