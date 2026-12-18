package ir.khamooshi.app

import android.app.Application
import android.content.Context
import ir.khamooshi.app.block.LockController
import ir.khamooshi.app.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class KhamooshiApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settingsStore by lazy { SettingsStore(this) }
    val lockController by lazy { LockController(this, settingsStore, appScope) }

    override fun onCreate() {
        super.onCreate()
        lockController // start loading settings right away
    }
}

val Context.khamooshi: KhamooshiApp get() = applicationContext as KhamooshiApp
