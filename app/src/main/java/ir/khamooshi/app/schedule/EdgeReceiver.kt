package ir.khamooshi.app.schedule

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import ir.khamooshi.app.khamooshi
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Wakes up at lock edges, after reboot, after an app update and after clock or time-zone changes,
 * then re-checks the lock and re-arms the next alarm.
 */
open class EdgeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.khamooshi
        val result = goAsync()
        app.appScope.launch {
            try {
                withTimeoutOrNull(8_000) { app.lockController.awaitLoaded() }
                app.lockController.refresh()
            } catch (t: Throwable) {
                Log.w("EdgeReceiver", "refresh failed for ${intent.action}", t)
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        const val ACTION_EDGE = "ir.khamooshi.app.action.EDGE"
    }
}
