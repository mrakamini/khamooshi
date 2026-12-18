package ir.khamooshi.app.report

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import ir.khamooshi.app.R
import ir.khamooshi.app.ui.Fa
import ir.khamooshi.app.ui.MainActivity

/** All notifications. Every call is safe to fail: a missing notification never blocks anything. */
object Notifier {
    const val CHANNEL_LOCK = "lock"
    private const val CHANNEL_WARN = "warnings"
    private const val CHANNEL_UNLOCK = "unlock"
    private const val CHANNEL_MORNING = "morning"

    private const val ID_WARN = 10
    private const val ID_UNLOCK = 11
    private const val ID_MORNING = 12

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_LOCK, context.getString(R.string.channel_lock), NotificationManager.IMPORTANCE_LOW),
                NotificationChannel(CHANNEL_WARN, context.getString(R.string.channel_warnings), NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CHANNEL_UNLOCK, context.getString(R.string.channel_unlock), NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CHANNEL_MORNING, context.getString(R.string.channel_morning), NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }

    fun lockSoon(context: Context, minutes: Int, startClock: String) = post(
        context, ID_WARN, CHANNEL_WARN,
        title = "${Fa.digits(minutes)} دقیقه دیگه خاموشی شروع می‌شه",
        text = "ساعت $startClock اپ‌های انتخابی قفل می‌شن. وقتشه کم‌کم آماده‌ی خواب بشی.",
        open = MainActivity.intent(context, null),
    )

    fun unlockEnding(context: Context, appName: String) = post(
        context, ID_UNLOCK, CHANNEL_UNLOCK,
        title = "یه دقیقه دیگه $appName قفل می‌شه",
        text = "کارت رو جمع‌وجور کن.",
        open = MainActivity.intent(context, null),
    )

    fun morning(context: Context, quietMinutes: Long) = post(
        context, ID_MORNING, CHANNEL_MORNING,
        title = "صبح بخیر",
        text = "دیشب ${Fa.duration(quietMinutes)} گوشی کاریت نداشت. گزارش رو ببین.",
        open = MainActivity.intent(context, MainActivity.OPEN_MORNING),
    )

    private fun post(context: Context, id: Int, channel: String, title: String, text: String, open: Intent) {
        try {
            ensureChannels(context)
            val pi = PendingIntent.getActivity(
                context, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val n = NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_moon)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            val allowed = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (allowed) NotificationManagerCompat.from(context).notify(id, n)
        } catch (t: Throwable) {
            Log.w("Notifier", "could not post notification", t)
        }
    }
}
