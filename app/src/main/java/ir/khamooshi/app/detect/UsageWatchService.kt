package ir.khamooshi.app.detect

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import ir.khamooshi.app.R
import ir.khamooshi.app.block.BlockActivity
import ir.khamooshi.app.khamooshi
import ir.khamooshi.app.ui.MainActivity

/** Fallback detector: checks the foreground app twice a second, only while a lock is on. */
class UsageWatchService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var lastEventTime = 0L

    private val tick = object : Runnable {
        override fun run() {
            try {
                poll()
            } catch (t: Throwable) {
                Log.w(TAG, "poll failed", t)
            }
            handler.postDelayed(this, POLL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        lastEventTime = System.currentTimeMillis() - 5_000
        handler.post(tick)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification(),
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
            )
        } catch (t: Throwable) {
            Log.w(TAG, "could not go foreground, stopping", t)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    private fun poll() {
        val controller = khamooshi.lockController
        if (controller.settings.value != null && controller.currentLock() == null) {
            stopSelf()
            return
        }
        if (getSystemService(PowerManager::class.java)?.isInteractive == false) return
        val usm = getSystemService(UsageStatsManager::class.java) ?: return
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(lastEventTime, now) ?: return
        val e = UsageEvents.Event()
        var newest: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            @Suppress("DEPRECATION")
            if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                newest = e.packageName
                lastEventTime = maxOf(lastEventTime, e.timeStamp + 1)
            }
        }
        if (newest != null && controller.shouldBlock(newest)) BlockActivity.show(this, newest)
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.channel_lock), NotificationManager.IMPORTANCE_LOW),
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_moon)
            .setContentTitle(getString(R.string.lock_running_title))
            .setContentText(getString(R.string.lock_running_text))
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    companion object {
        private const val TAG = "UsageWatchService"
        private const val POLL_MS = 500L
        private const val NOTIFICATION_ID = 1
        private const val CHANNEL = "lock"

        @Volatile private var running = false

        fun start(context: Context) {
            if (running) return
            ContextCompat.startForegroundService(context, Intent(context, UsageWatchService::class.java))
        }

        fun stop(context: Context) {
            if (!running) return
            context.stopService(Intent(context, UsageWatchService::class.java))
        }
    }
}
