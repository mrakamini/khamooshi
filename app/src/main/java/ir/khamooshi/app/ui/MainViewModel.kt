package ir.khamooshi.app.ui

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ir.khamooshi.app.data.AppSettings
import ir.khamooshi.app.detect.AccessibilityDetector
import ir.khamooshi.app.detect.UsageStatsDetector
import ir.khamooshi.app.khamooshi
import ir.khamooshi.app.schedule.ActiveLock
import ir.khamooshi.app.schedule.DaySchedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek

data class AppItem(val packageName: String, val label: String, val alwaysOpen: Boolean)

data class PermissionStatus(
    val accessibility: Boolean = false,
    val usageAccess: Boolean = false,
    val overlay: Boolean = false,
    val exactAlarm: Boolean = true,
    val notifications: Boolean = true,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val controller = app.khamooshi.lockController
    private val store = app.khamooshi.settingsStore

    val settings: StateFlow<AppSettings?> = controller.settings

    private val _lock = MutableStateFlow<ActiveLock?>(null)
    val lock: StateFlow<ActiveLock?> = _lock.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionStatus())
    val permissions: StateFlow<PermissionStatus> = _permissions.asStateFlow()

    private val _apps = MutableStateFlow<List<AppItem>?>(null)
    val apps: StateFlow<List<AppItem>?> = _apps.asStateFlow()

    init {
        viewModelScope.launch {
            while (true) {
                _lock.value = controller.currentLock()
                delay(5_000)
            }
        }
        loadApps()
    }

    /** Called when the screen comes back, for example after the user returns from system settings. */
    fun onResume() {
        val ctx = getApplication<Application>()
        _permissions.value = PermissionStatus(
            accessibility = AccessibilityDetector.isUsable(ctx),
            usageAccess = UsageStatsDetector.hasUsageAccess(ctx),
            overlay = Settings.canDrawOverlays(ctx),
            exactAlarm = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms(),
            notifications = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED,
        )
        _lock.value = controller.currentLock()
        controller.refresh()
    }

    fun setDay(day: DayOfWeek, schedule: DaySchedule) {
        viewModelScope.launch { store.setDay(day, schedule) }
    }

    fun toggleApp(pkg: String) {
        val current = settings.value?.selectedApps ?: return
        if (_apps.value?.firstOrNull { it.packageName == pkg }?.alwaysOpen != false) return
        viewModelScope.launch { store.setSelectedApps(if (pkg in current) current - pkg else current + pkg) }
    }

    fun sleepNow() {
        viewModelScope.launch {
            controller.sleepNow()
            delay(300)
            _lock.value = controller.currentLock()
        }
    }

    private fun loadApps() {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            _apps.value = withContext(Dispatchers.IO) {
                val pm = ctx.packageManager
                val protected = controller.protectedApps()
                pm.queryIntentActivities(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0,
                ).map { it.activityInfo.applicationInfo }
                    .distinctBy { it.packageName }
                    .filter { it.packageName != ctx.packageName }
                    .map { AppItem(it.packageName, pm.getApplicationLabel(it).toString(), it.packageName in protected) }
                    .sortedWith(compareBy<AppItem> { it.alwaysOpen }.thenBy { it.label })
            }
        }
    }
}
