package io.github.varadaraj772.muto

import android.app.Application
import io.github.varadaraj772.muto.core.AppContainer

class MutoApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
