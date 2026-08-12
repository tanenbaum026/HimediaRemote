package com.himedia.remote

import android.app.Application

class HimediaRemoteApp : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        lateinit var instance: HimediaRemoteApp
            private set
    }
}
