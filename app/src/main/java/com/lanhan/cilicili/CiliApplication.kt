package com.lanhan.cilicili

import android.app.Application
import com.lanhan.cilicili.di.AppContainer

class CiliApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.start()
    }
}
