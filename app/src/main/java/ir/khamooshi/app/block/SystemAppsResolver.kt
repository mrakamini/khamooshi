package ir.khamooshi.app.block

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager

/** Asks the system which apps are the dialer, SMS app, launcher, keyboard and so on, right now. */
object SystemAppsResolver {

    fun resolve(context: Context): SystemApps {
        val pm = context.packageManager
        fun handlers(intent: Intent): Set<String> = runCatching {
            pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
                .mapNotNull { it.activityInfo?.packageName }.toSet()
        }.getOrDefault(emptySet())

        val telecom = context.getSystemService(TelecomManager::class.java)
        val dialers = handlers(Intent(Intent.ACTION_DIAL, Uri.parse("tel:"))) +
            setOfNotNull(
                runCatching { telecom?.defaultDialerPackage }.getOrNull(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching { telecom?.systemDialerPackage }.getOrNull()
                } else null,
            )
        val sms = handlers(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))) +
            setOfNotNull(runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull())
        val launchers = handlers(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        val keyboards = runCatching {
            context.getSystemService(InputMethodManager::class.java)
                ?.enabledInputMethodList?.map { it.packageName }?.toSet()
        }.getOrNull().orEmpty()
        val clocks = handlers(Intent(AlarmClock.ACTION_SHOW_ALARMS)) + handlers(Intent(AlarmClock.ACTION_SET_ALARM))
        val settings = handlers(Intent(Settings.ACTION_SETTINGS))
        val installers = handlers(Intent(Intent.ACTION_DELETE, Uri.parse("package:${context.packageName}")))

        return SystemApps(
            ownPackage = context.packageName,
            dialers = dialers,
            sms = sms,
            launchers = launchers,
            keyboards = keyboards,
            clocks = clocks,
            settings = settings,
            installers = installers,
        )
    }
}
