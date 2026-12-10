package com.beamerfotos.app

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import com.beamerfotos.app.data.CrashLog
import com.beamerfotos.app.data.MediaLibrary
import com.beamerfotos.app.data.PhotoStore
import com.beamerfotos.app.data.SettingsStore
import com.beamerfotos.app.image.ImageLoader
import com.beamerfotos.app.music.MusicLibrary
import com.beamerfotos.app.music.MusicPlayer
import com.beamerfotos.app.music.RadioStore
import com.beamerfotos.app.server.UploadServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Hält die Bausteine der App einmal für die ganze Laufzeit. */
class AppGraph private constructor(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = SettingsStore(context)
    val store = PhotoStore(context, settings, scope)
    val media = MediaLibrary(context, scope)
    val music = MusicPlayer(context)
    val musicLibrary = MusicLibrary(context, store)
    val radio = RadioStore(context)
    val server = UploadServer(context, store, settings, music, radio)

    companion object {
        @Volatile private var instance: AppGraph? = null

        fun get(context: Context): AppGraph = instance ?: synchronized(this) {
            instance ?: run {
                val app = context.applicationContext
                CrashLog.install(app)
                ImageLoader.init(app)
                app.registerComponentCallbacks(object : ComponentCallbacks2 {
                    override fun onTrimMemory(level: Int) {
                        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) ImageLoader.trim(level)
                    }
                    override fun onConfigurationChanged(newConfig: Configuration) {}
                    @Suppress("OVERRIDE_DEPRECATION")
                    override fun onLowMemory() = ImageLoader.trim(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
                })
                AppGraph(app).also { instance = it }
            }
        }
    }
}
