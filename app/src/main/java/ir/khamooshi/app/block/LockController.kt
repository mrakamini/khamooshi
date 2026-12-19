package ir.khamooshi.app.block

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import ir.khamooshi.app.data.AppSettings
import ir.khamooshi.app.data.HistoryDao
import ir.khamooshi.app.data.NightEntity
import ir.khamooshi.app.data.SettingsStore
import ir.khamooshi.app.data.SoundPrefs
import ir.khamooshi.app.sound.SleepSoundKind
import ir.khamooshi.app.sound.SleepSoundService
import ir.khamooshi.app.data.UnlockEntity
import ir.khamooshi.app.detect.Detectors
import ir.khamooshi.app.detect.ForegroundTracker
import ir.khamooshi.app.report.NightStats
import ir.khamooshi.app.report.NightSummary
import ir.khamooshi.app.report.Notifier
import ir.khamooshi.app.schedule.ActiveLock
import ir.khamooshi.app.schedule.AntiImpulse
import ir.khamooshi.app.schedule.ClockSnapshot
import ir.khamooshi.app.schedule.EdgeScheduler
import ir.khamooshi.app.schedule.LockConfig
import ir.khamooshi.app.schedule.LockEngine
import ir.khamooshi.app.schedule.TempUnlock
import ir.khamooshi.app.ui.Fa
import ir.khamooshi.app.unlock.UnlockRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The one place that answers "is the lock on?" and "should this app be blocked?", and that runs
 * the side effects of the lock: history, warnings, unlock expiry and the next alarm.
 * Every answer fails open: on any error it says "not locked / do not block".
 */
class LockController(
    private val context: Context,
    private val store: SettingsStore,
    private val history: HistoryDao,
    private val scope: CoroutineScope,
) {
    private val _settings = MutableStateFlow<AppSettings?>(null)

    /** Null until the stored settings are loaded. While null nothing is blocked. */
    val settings: StateFlow<AppSettings?> = _settings.asStateFlow()

    private val refreshMutex = Mutex()
    @Volatile private var pendingLockWrite: Any? = NONE
    @Volatile private var promoting = false
    @Volatile private var protectedCache: Set<String>? = null
    @Volatile private var protectedCacheAt = 0L
    @Volatile private var lastStop: Pair<String, Long>? = null

    init {
        scope.launch {
            store.settings.collect {
                _settings.value = it
                pendingLockWrite = NONE
                promoting = false
                refresh()
            }
        }
    }

    suspend fun awaitLoaded(): AppSettings = settings.filterNotNull().first()

    fun clock() = ClockSnapshot(System.currentTimeMillis(), SystemClock.elapsedRealtime(), bootCount())

    fun currentLock(): ActiveLock? = try {
        val s = settings.value
        if (s == null) {
            null
        } else {
            val c = clock()
            val zone = ZoneId.systemDefault()
            val eval = LockEngine.evaluate(
                s.effective.schedule, s.activeLock, s.sleepNow, c, zone, s.effective.enabled,
            )
            if (eval.changed) persistLock(s.activeLock, eval.lock, c)
            if (eval.lock == null && s.pending != null && !promoting) {
                val today = Instant.ofEpochMilli(c.wallMillis).atZone(zone).toLocalDate()
                val r = AntiImpulse.promote(s.effective, s.pending, lockActive = false, today = today)
                if (!r.delayed) {
                    promoting = true
                    scope.launch { runCatching { store.setConfig(r.effective, null) } }
                }
            }
            eval.lock
        }
    } catch (t: Throwable) {
        Log.w(TAG, "currentLock failed, failing open", t)
        null
    }

    /** True while an emergency unlock for [packageName] is running. */
    fun isUnlocked(packageName: String?): Boolean {
        val u = settings.value?.tempUnlock ?: return false
        return u.packageName == packageName && u.isActive(clock())
    }

    fun shouldBlock(packageName: String?): Boolean = try {
        val s = settings.value
        s != null && !isUnlocked(packageName) &&
            BlockRules.shouldBlock(packageName, currentLock() != null, s.effective.apps, protectedApps())
    } catch (t: Throwable) {
        Log.w(TAG, "shouldBlock failed, failing open", t)
        false
    }

    fun protectedApps(): Set<String> {
        val now = SystemClock.elapsedRealtime()
        val cached = protectedCache
        if (cached != null && now - protectedCacheAt < PROTECTED_TTL_MS) return cached
        return ProtectedApps.build(SystemAppsResolver.resolve(context)).also {
            protectedCache = it
            protectedCacheAt = now
        }
    }

    fun onForeground(packageName: String) {
        runCatching { ForegroundTracker.update(packageName, context.packageName) }
    }

    // ---------------------------------------------------------------- settings changes

    /** The night a loosening change would wait for right now, or null if it applies at once. */
    fun guardedNight(): LocalDate? = settings.value?.let {
        AntiImpulse.guardedNight(it.effective, currentLock(), System.currentTimeMillis(), ZoneId.systemDefault())
    }

    /** Applies a settings change with the anti-impulse rule. The result says if part of it waits. */
    suspend fun requestConfig(requested: LockConfig): AntiImpulse.Result {
        val s = awaitLoaded()
        val lock = currentLock()
        val result = AntiImpulse.request(s.effective, requested, guardedNight())
        store.setConfig(result.effective, result.pending)
        // A later end time is stricter, so it applies to the lock that is already running.
        if (lock != null) {
            LockEngine.nightWindow(result.effective.schedule, lock.night, ZoneId.systemDefault(), ignoreEnabled = true)
                ?.endMillis
                ?.let { LockEngine.extendedLock(lock, it) }
                ?.let { store.setActiveLock(it) }
        }
        return result
    }

    /** "همین الان می‌خوابم": lock from now until tonight's normal end. */
    suspend fun sleepNow() {
        val s = awaitLoaded()
        LockEngine.sleepNowWindow(s.effective.schedule, System.currentTimeMillis(), ZoneId.systemDefault())
            ?.let { store.setSleepNow(it) }
    }

    // ---------------------------------------------------------------- sleep sound

    /**
     * Starts the chosen sound for the night if auto-play is on, it is not playing, and the user
     * has not stopped it tonight. Called when the lock starts and when a night screen opens.
     */
    fun autoStartSound() {
        try {
            val s = settings.value ?: return
            val lock = currentLock() ?: return
            if (!s.sound.auto || s.sound.stoppedNight == lock.night) return
            if (SleepSoundService.playing.value != null) return
            SleepSoundService.start(context, s.sound.kind, s.sound.timerMinutes)
        } catch (t: Throwable) {
            Log.w(TAG, "could not auto-start sound", t)
        }
    }

    /** Plays [kind] now, from a button. */
    suspend fun playSound(kind: SleepSoundKind) {
        val s = awaitLoaded()
        store.setSound(s.sound.copy(kind = kind, stoppedNight = null))
        SleepSoundService.start(context, kind, s.sound.timerMinutes)
    }

    /** Stops the sound, from a button. During a lock it then stays off for the rest of the night. */
    suspend fun stopSound() {
        SleepSoundService.stop(context)
        val s = awaitLoaded()
        currentLock()?.let { store.setSound(s.sound.copy(stoppedNight = it.night)) }
    }

    suspend fun setSoundPrefs(prefs: SoundPrefs) = store.setSound(prefs)

    // ---------------------------------------------------------------- emergency unlock

    suspend fun unlocksTonight(): Int = currentLock()?.let { history.countUnlocks(it.night.toEpochDay()) } ?: 0

    suspend fun previousReasons(): Set<String> = history.allNormalizedReasons().toSet()

    /** Opens only [packageName] for 10 minutes and saves the reason. */
    suspend fun grantUnlock(packageName: String, appName: String, reason: String): Boolean {
        val lock = currentLock() ?: return false
        val c = clock()
        val length = UnlockRules.UNLOCK_MINUTES * 60_000
        store.setTempUnlock(TempUnlock(packageName, c.wallMillis + length, c.elapsedMillis + length, c.bootCount))
        history.insertNight(NightEntity(lock.night.toEpochDay(), c.wallMillis, lock.endWallMillis))
        history.insertUnlock(
            UnlockEntity(
                night = lock.night.toEpochDay(),
                atWall = c.wallMillis,
                packageName = packageName,
                appName = appName,
                reason = reason.trim(),
                normalizedReason = UnlockRules.normalize(reason),
            ),
        )
        return true
    }

    /** Counts "stopped and turned back" once per app per few seconds. */
    fun onBlockShown(packageName: String) {
        val now = SystemClock.elapsedRealtime()
        val last = lastStop
        if (last != null && last.first == packageName && now - last.second < 5_000) return
        lastStop = packageName to now
        val night = currentLock()?.night ?: return
        scope.launch { runCatching { history.addStop(night.toEpochDay()) } }
    }

    // ---------------------------------------------------------------- the periodic check

    /** Re-checks everything and arms the next alarm. Safe to call often. */
    fun refresh() {
        scope.launch {
            try {
                refreshMutex.withLock { doRefresh() }
            } catch (t: Throwable) {
                Log.w(TAG, "refresh failed", t)
            }
        }
    }

    private suspend fun doRefresh() {
        val s = settings.value ?: return
        val zone = ZoneId.systemDefault()
        val c = clock()
        val lock = currentLock()
        val candidates = mutableListOf<Long>()
        fun atWall(wall: Long) = c.elapsedMillis + (wall - c.wallMillis)

        lock?.let { candidates += it.endElapsedMillis }

        s.tempUnlock?.let { u ->
            if (!u.isActive(c) || lock == null) {
                store.setTempUnlock(null)
                val fg = ForegroundTracker.lastPackage
                if (lock != null && fg == u.packageName && shouldBlock(fg)) BlockActivity.show(context, fg)
            } else {
                val remaining = u.remainingMillis(c)
                // Small tolerance: alarms can fire a few seconds early.
                if (!u.warned && remaining <= UnlockRules.WARNING_BEFORE_END_MS + 5_000) {
                    Notifier.unlockEnding(context, appLabel(u.packageName))
                    store.setTempUnlock(u.copy(warned = true))
                } else if (!u.warned) {
                    candidates += c.elapsedMillis + remaining - UnlockRules.WARNING_BEFORE_END_MS
                }
                candidates += c.elapsedMillis + remaining
            }
        }

        val eff = s.effective
        if (lock == null) {
            LockEngine.nextNight(eff.schedule, c.wallMillis, zone, eff.enabled)?.let { next ->
                val minutesLeft = (next.startMillis - c.wallMillis) / 60_000.0
                val start = Instant.ofEpochMilli(next.startMillis).atZone(zone)
                val startClock = Fa.clock(start.hour, start.minute)
                if (eff.apps.isNotEmpty()) {
                    if (minutesLeft <= 5 && s.warned5Night != next.night) {
                        Notifier.lockSoon(context, 5, startClock)
                        store.setWarned(5, next.night)
                        store.setWarned(30, next.night)
                    } else if (minutesLeft in 5.0..30.0 && s.warned30Night != next.night) {
                        Notifier.lockSoon(context, 30, startClock)
                        store.setWarned(30, next.night)
                    }
                }
                listOf(30L, 5L, 0L).map { atWall(next.startMillis - it * 60_000) }
                    .filter { it > c.elapsedMillis }
                    .let { candidates += it }
            }
        }

        EdgeScheduler.scheduleAt(context, candidates.filter { it > c.elapsedMillis }.minOrNull())
        val active = Detectors.active(context)
        Detectors.all.forEach { it.onLockChanged(context, lock != null && it == active) }
    }

    // ---------------------------------------------------------------- lock start and end

    private fun persistLock(old: ActiveLock?, new: ActiveLock?, c: ClockSnapshot) {
        if (pendingLockWrite == new) return
        pendingLockWrite = new
        scope.launch {
            try {
                store.setActiveLock(new)
                if (new != null && (old == null || old.night != new.night)) {
                    history.insertNight(NightEntity(new.night.toEpochDay(), c.wallMillis, new.endWallMillis))
                    // May be refused while the app is in the background; then a night screen starts it.
                    awaitStored(new)
                    autoStartSound()
                }
                if (old != null && (new == null || old.night != new.night)) onLockEnded(old, c)
            } catch (t: Throwable) {
                Log.w(TAG, "could not save lock change", t)
            }
        }
    }

    private suspend fun onLockEnded(old: ActiveLock, c: ClockSnapshot) {
        val night = old.night.toEpochDay()
        val end = minOf(c.wallMillis, old.endWallMillis)
        history.finishNight(night, end)
        store.setTempUnlock(null)
        SleepSoundService.stop(context)
        if (c.wallMillis - old.endWallMillis < MORNING_WINDOW_MS) {
            val n = history.nightsSince(night).first().firstOrNull { it.night == night }
            if (n != null) {
                val summary = NightSummary(old.night, n.startWall, n.plannedEndWall, n.endWall, n.stops, n.unlocks)
                Notifier.morning(context, NightStats.quietMinutes(summary))
            }
        }
    }

    private suspend fun awaitStored(lock: ActiveLock) {
        kotlinx.coroutines.withTimeoutOrNull(2_000) { settings.first { it?.activeLock == lock } }
    }

    fun appLabel(pkg: String): String = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault("این اپ")

    private fun bootCount(): Int? = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
    }.getOrNull()?.takeIf { it >= 0 }

    private companion object {
        const val TAG = "LockController"
        const val PROTECTED_TTL_MS = 60_000L
        const val MORNING_WINDOW_MS = 6 * 60 * 60_000L
        val NONE = Any()
    }
}
