package com.amil.treblewave

import android.app.Application
import com.amil.treblewave.di.AppContainer

class YtmApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
