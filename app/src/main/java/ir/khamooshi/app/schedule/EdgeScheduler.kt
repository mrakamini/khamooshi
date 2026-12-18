package ir.khamooshi.app.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log

/** Arms one alarm for the next moment the lock can start or end. */
object EdgeScheduler {

    fun schedule(context: Context, edge: Edge?) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, EdgeReceiver::class.java).setAction(EdgeReceiver.ACTION_EDGE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (edge == null) {
            alarms.cancel(pending)
            return
        }
        val (type, at) = when (edge) {
            is Edge.LockEnds -> AlarmManager.ELAPSED_REALTIME_WAKEUP to edge.elapsedMillis
            is Edge.NightStarts -> AlarmManager.RTC_WAKEUP to edge.wallMillis
        }
        try {
            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
            if (exact) alarms.setExactAndAllowWhileIdle(type, at, pending)
            else alarms.setAndAllowWhileIdle(type, at, pending)
        } catch (e: SecurityException) {
            Log.w("EdgeScheduler", "exact alarm refused, using inexact", e)
            alarms.setAndAllowWhileIdle(type, at, pending)
        }
    }
}
