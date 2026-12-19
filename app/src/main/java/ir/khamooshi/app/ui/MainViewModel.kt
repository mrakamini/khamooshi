package ir.khamooshi.app.ui

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ir.khamooshi.app.data.AppSettings
import ir.khamooshi.app.data.UnlockEntity
import ir.khamooshi.app.detect.AccessibilityDetector
import ir.khamooshi.app.detect.UsageStatsDetector
import ir.khamooshi.app.khamooshi
import ir.khamooshi.app.report.NightSummary
import ir.khamooshi.app.schedule.ActiveLock
import ir.khamooshi.app.schedule.AntiImpulse
import ir.khamooshi.app.schedule.DaySchedule
import ir.khamooshi.app.schedule.LockConfig
import ir.khamooshi.app.schedule.LockEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class AppItem(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?,
    val alwaysOpen: Boolean,
    val suggested: Boolean,
    val minutesLastNight: Long?,
)

data class PermissionStatus(
    val accessibility: Boolean = false,
    val usageAccess: Boolean = false,
    val overlay: Boolean = false,
    val exactAlarm: Boolean = true,
    val notifications: Boolean = true,
    val battery: Boolean = true,
) {
    val detection: Boolean get() = accessibility || (usageAccess && overlay)
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val controller = app.khamooshi.lockController
    private val history = app.khamooshi.history

    val settings: StateFlow<AppSettings?> = controller.settings

    private val _lock = MutableStateFlow<ActiveLock?>(null)
    val lock: StateFlow<ActiveLock?> = _lock.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionStatus())
    val permissions: StateFlow<PermissionStatus> = _permissions.asStateFlow()

    private val _apps = MutableStateFlow<List<AppItem>?>(null)
    val apps: StateFlow<List<AppItem>?> = _apps.asStateFlow()

    /** A plain-words note after a change, for example that it applies from tomorrow night. */
    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    /** History for the last 60 nights, newest first. */
    val nights: StateFlow<List<NightSummary>> = history.nightsSince(LocalDate.now().minusDays(60).toEpochDay())
        .map { list ->
            list.map {
                NightSummary(LocalDate.ofEpochDay(it.night), it.startWall, it.plannedEndWall, it.endWall, it.stops, it.unlocks)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val answers: StateFlow<Map<LocalDate, Int?>> = history.nightsSince(LocalDate.now().minusDays(60).toEpochDay())
        .map { list -> list.associate { LocalDate.ofEpochDay(it.night) to it.reasonAnswer } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    @OptIn(ExperimentalCoroutinesApi::class)
    val lastReason: StateFlow<UnlockEntity?> = nights
        .map { list -> list.firstOrNull { it.finished }?.night }
        .flatMapLatest { night -> night?.let { history.lastUnlockOf(it.toEpochDay()) } ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            while (true) {
                _lock.value = controller.currentLock()
                delay(5_000)
            }
        }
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
            battery = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName),
        )
        _lock.value = controller.currentLock()
        controller.refresh()
    }

    fun clearNotice() {
        _notice.value = null
    }

    // ---------------------------------------------------------------- changes (anti-impulse rule)

    /** True if loosening the lock right now would only apply from the next night. */
    fun looseningIsDelayed(): Boolean = controller.guardedNight() != null

    private fun apply(requested: LockConfig, strictNote: String? = null, delayedNote: String? = null) {
        viewModelScope.launch {
            val before = settings.value?.effective
            val r = controller.requestConfig(requested)
            _notice.value = when {
                r.delayed -> delayedNote ?: "این تغییر از فردا شب اعمال می‌شه، چون قفل روشنه یا کمتر از یه ساعت بهش مونده. " +
                    "این‌جوری یه تصمیم لحظه‌ای نمی‌تونه امشبت رو خراب کنه."
                before != null && r.effective != before && AntiImpulse.stricterOf(before, requested) == requested ->
                    strictNote
                else -> null
            }
            _lock.value = controller.currentLock()
        }
    }

    fun setEnabled(on: Boolean) {
        val d = settings.value?.desired ?: return
        apply(
            d.copy(enabled = on),
            delayedNote = "خاموش کردن از فردا شب اعمال می‌شه. امشب قفل مثل همیشه کار می‌کنه، " +
                "چون یا الان روشنه یا کمتر از یه ساعت بهش مونده. " +
                "این‌جوری اگه نصف‌شب وسوسه شدی، نمی‌تونی با یه دکمه قفل رو برداری.",
        )
    }

    /** Sets the same start or end time on every night, keeping which nights are on. */
    fun setAllDays(startMinute: Int? = null, endMinute: Int? = null) {
        val d = settings.value?.desired ?: return
        val week = ir.khamooshi.app.schedule.WeekSchedule(
            DayOfWeek.entries.associateWith { day ->
                val old = d.schedule.forDay(day)
                old.copy(startMinute = startMinute ?: old.startMinute, endMinute = endMinute ?: old.endMinute)
            },
        )
        apply(d.copy(schedule = week), strictNote = "برای همه‌ی شب‌ها ثبت شد.")
    }

    fun setDay(day: DayOfWeek, schedule: DaySchedule) {
        val d = settings.value?.desired ?: return
        apply(d.copy(schedule = d.schedule.with(day, schedule)), strictNote = "ثبت شد و همین الان اعمال شد.")
    }

    fun saveApps(selected: Set<String>) {
        val d = settings.value?.desired ?: return
        val allowed = selected.filterNot { pkg -> _apps.value?.firstOrNull { it.packageName == pkg }?.alwaysOpen == true }
        apply(d.copy(apps = allowed.toSet()), strictNote = "ذخیره شد. اپ‌های جدید همین امشب قفل می‌شن.")
    }

    fun setWaitMinutes(minutes: Int) {
        val d = settings.value?.desired ?: return
        apply(d.copy(waitMinutes = minutes), strictNote = "ثبت شد و همین الان اعمال شد.")
    }

    fun setSound(prefs: ir.khamooshi.app.data.SoundPrefs) {
        viewModelScope.launch { controller.setSoundPrefs(prefs) }
    }

    fun sleepNow() {
        viewModelScope.launch {
            controller.sleepNow()
            delay(300)
            _lock.value = controller.currentLock()
        }
    }

    fun answer(night: LocalDate, yes: Boolean) {
        viewModelScope.launch { history.setAnswer(night.toEpochDay(), if (yes) 1 else 0) }
    }

    fun finishOnboarding() {
        viewModelScope.launch { getApplication<Application>().khamooshi.settingsStore.setOnboardingDone() }
    }

    // ---------------------------------------------------------------- app list

    fun loadApps() {
        if (_apps.value != null) return
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            _apps.value = withContext(Dispatchers.IO) {
                val pm = ctx.packageManager
                val protected = controller.protectedApps()
                val browsers = runCatching {
                    pm.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")), PackageManager.MATCH_ALL)
                        .map { it.activityInfo.packageName }.toSet()
                }.getOrDefault(emptySet())
                val usage = lastNightUsage()
                val iconPx = (40 * ctx.resources.displayMetrics.density).toInt()
                pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                    .map { it.activityInfo.applicationInfo }
                    .distinctBy { it.packageName }
                    .filter { it.packageName != ctx.packageName }
                    .map { info ->
                        val pkg = info.packageName
                        AppItem(
                            packageName = pkg,
                            label = pm.getApplicationLabel(info).toString(),
                            icon = runCatching { pm.getApplicationIcon(info).toBitmap(iconPx, iconPx).asImageBitmap() }.getOrNull(),
                            alwaysOpen = pkg in protected,
                            suggested = pkg in SUGGESTED || pkg in browsers ||
                                info.category == ApplicationInfo.CATEGORY_GAME,
                            minutesLastNight = usage?.get(pkg),
                        )
                    }
                    .sortedBy { it.label }
            }
        }
    }

    /** Foreground minutes per app during last night, only if usage access is already granted. */
    private fun lastNightUsage(): Map<String, Long>? {
        val ctx = getApplication<Application>()
        if (!UsageStatsDetector.hasUsageAccess(ctx)) return null
        val s = settings.value ?: return null
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val window = listOf(today.minusDays(1), today.minusDays(2)).firstNotNullOfOrNull { d ->
            LockEngine.nightWindow(s.desired.schedule, d, zone, ignoreEnabled = true)?.takeIf { it.endMillis <= now }
        } ?: return null
        return runCatching {
            ctx.getSystemService(UsageStatsManager::class.java)
                .queryAndAggregateUsageStats(window.startMillis, window.endMillis)
                .mapValues { it.value.totalTimeInForeground / 60_000 }
                .filterValues { it > 0 }
        }.getOrNull()
    }

    private companion object {
        val SUGGESTED = setOf(
            "com.instagram.android",
            // Telegram and common forks
            "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus",
            "org.thunderdog.challegram", "tw.nekomimi.nekogram", "nekox.messenger",
            "com.exteragram.messenger", "ir.ilmili.telegraph", "com.hanista.mobogram",
            "com.whatsapp", "com.whatsapp.w4b",
            "com.google.android.youtube",
            "ir.resaneh1.iptv", // Rubika
            "ir.eitaa.messenger",
            "ir.nasim", // Bale
            "com.twitter.android",
            "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
        )
    }
}
