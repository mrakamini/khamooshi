package ir.khamooshi.app.detect

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.util.Log

/** A way of learning which app is in the foreground. */
interface ForegroundAppDetector {
    /** True when the needed permissions are granted and this detector can run. */
    fun isUsable(context: Context): Boolean

    /** [shouldRun] is true only while a lock is on and this is the detector in use. */
    fun onLockChanged(context: Context, shouldRun: Boolean)
}

/** Primary: the accessibility service. The system runs it, so there is nothing to start or stop. */
object AccessibilityDetector : ForegroundAppDetector {
    override fun isUsable(context: Context): Boolean = runCatching {
        val enabled = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ).orEmpty()
        val me = ComponentName(context, KhamooshiAccessibilityService::class.java)
        enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }.getOrDefault(false)

    override fun onLockChanged(context: Context, shouldRun: Boolean) = Unit
}

/** Fallback: polls UsageStatsManager from a foreground service, only during the lock. */
object UsageStatsDetector : ForegroundAppDetector {
    override fun isUsable(context: Context): Boolean = hasUsageAccess(context) && Settings.canDrawOverlays(context)

    override fun onLockChanged(context: Context, shouldRun: Boolean) {
        try {
            if (shouldRun) UsageWatchService.start(context) else UsageWatchService.stop(context)
        } catch (t: Throwable) {
            Log.w("UsageStatsDetector", "could not change service state", t)
        }
    }

    fun hasUsageAccess(context: Context): Boolean = runCatching {
        val ops = context.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)
}

object Detectors {
    val all: List<ForegroundAppDetector> = listOf(AccessibilityDetector, UsageStatsDetector)

    /** The detector to use now: accessibility first, then the fallback. Null if neither can run. */
    fun active(context: Context): ForegroundAppDetector? = all.firstOrNull { it.isUsable(context) }
}
