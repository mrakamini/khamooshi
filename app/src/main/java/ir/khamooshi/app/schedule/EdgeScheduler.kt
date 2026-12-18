package ir.khamooshi.app.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log

/**
 * Arms one alarm for the next moment something can change: a warning, a lock start or end, or the
 * end of an emergency unlock. Time since boot is used, so clock changes do not move it.
 */
object EdgeScheduler {

    fun scheduleAt(context: Context, elapsedMillis: Long?) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, EdgeReceiver::class.java).setAction(EdgeReceiver.ACTION_EDGE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (elapsedMillis == null) {
            alarms.cancel(pending)
            return
        }
        val type = AlarmManager.ELAPSED_REALTIME_WAKEUP
        try {
            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
            if (exact) alarms.setExactAndAllowWhileIdle(type, elapsedMillis, pending)
            else alarms.setAndAllowWhileIdle(type, elapsedMillis, pending)
        } catch (e: SecurityException) {
            Log.w("EdgeScheduler", "exact alarm refused, using inexact", e)
            alarms.setAndAllowWhileIdle(type, elapsedMillis, pending)
        }
    }
}
