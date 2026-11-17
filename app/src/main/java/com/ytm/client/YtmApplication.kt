package com.ytm.client

import android.app.Application
import com.ytm.client.di.AppContainer

class YtmApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
