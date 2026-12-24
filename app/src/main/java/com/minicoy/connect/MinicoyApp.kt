package com.minicoy.connect

import android.app.Application
import com.minicoy.connect.data.AppContainer

class MinicoyApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        registerActivityLifecycleCallbacks(container.front)
        if (container.isBackendConfigured) container.push.init()
    }
}
