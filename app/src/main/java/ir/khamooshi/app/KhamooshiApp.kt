package ir.khamooshi.app

import android.app.Application
import android.content.Context
import ir.khamooshi.app.block.LockController
import ir.khamooshi.app.data.HistoryDatabase
import ir.khamooshi.app.data.SettingsStore
import ir.khamooshi.app.report.Notifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class KhamooshiApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settingsStore by lazy { SettingsStore(this) }
    val history by lazy { HistoryDatabase.create(this).dao() }
    val lockController by lazy { LockController(this, settingsStore, history, appScope) }

    override fun onCreate() {
        super.onCreate()
        runCatching { Notifier.ensureChannels(this) }
        lockController // start loading settings right away
    }
}

val Context.khamooshi: KhamooshiApp get() = applicationContext as KhamooshiApp
