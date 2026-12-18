package ir.khamooshi.app.block

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import ir.khamooshi.app.data.AppSettings
import ir.khamooshi.app.data.SettingsStore
import ir.khamooshi.app.detect.Detectors
import ir.khamooshi.app.schedule.ActiveLock
import ir.khamooshi.app.schedule.ClockSnapshot
import ir.khamooshi.app.schedule.EdgeScheduler
import ir.khamooshi.app.schedule.LockEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * The one place that answers "is the lock on?" and "should this app be blocked?".
 * Every public call fails open: on any error it answers "not locked / do not block".
 */
class LockController(
    private val context: Context,
    private val store: SettingsStore,
    private val scope: CoroutineScope,
) {
    private val _settings = MutableStateFlow<AppSettings?>(null)

    /** Null until the stored settings are loaded. While null nothing is blocked. */
    val settings: StateFlow<AppSettings?> = _settings.asStateFlow()

    @Volatile private var pendingWrite: Any? = NONE
    @Volatile private var protectedCache: Set<String>? = null
    @Volatile private var protectedCacheAt = 0L

    init {
        scope.launch {
            store.settings.collect {
                _settings.value = it
                pendingWrite = NONE
                refresh()
            }
        }
    }

    suspend fun awaitLoaded(): AppSettings = settings.filterNotNull().first()

    fun currentLock(): ActiveLock? = try {
        val s = settings.value
        if (s == null) {
            null
        } else {
            val eval = LockEngine.evaluate(s.schedule, s.activeLock, s.sleepNow, clock(), ZoneId.systemDefault())
            if (eval.changed) persist(eval.lock)
            eval.lock
        }
    } catch (t: Throwable) {
        Log.w(TAG, "currentLock failed, failing open", t)
        null
    }

    fun shouldBlock(packageName: String?): Boolean = try {
        val s = settings.value
        s != null && BlockRules.shouldBlock(packageName, currentLock() != null, s.selectedApps, protectedApps())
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

    /** Re-checks the lock, arms the next alarm and starts or stops the fallback detector. */
    fun refresh() {
        try {
            val s = settings.value ?: return
            val lock = currentLock()
            EdgeScheduler.schedule(context, LockEngine.nextEdge(s.schedule, lock, clock(), ZoneId.systemDefault()))
            val active = Detectors.active(context)
            Detectors.all.forEach { it.onLockChanged(context, lock != null && it == active) }
        } catch (t: Throwable) {
            Log.w(TAG, "refresh failed", t)
        }
    }

    /** "همین الان می‌خوابم": lock from now until tonight's normal end. */
    suspend fun sleepNow() {
        val s = awaitLoaded()
        LockEngine.sleepNowWindow(s.schedule, System.currentTimeMillis(), ZoneId.systemDefault())
            ?.let { store.setSleepNow(it) }
    }

    private fun persist(lock: ActiveLock?) {
        if (pendingWrite == lock) return
        pendingWrite = lock
        scope.launch {
            runCatching { store.setActiveLock(lock) }.onFailure { Log.w(TAG, "could not save lock", it) }
        }
    }

    private fun clock() = ClockSnapshot(System.currentTimeMillis(), SystemClock.elapsedRealtime(), bootCount())

    private fun bootCount(): Int? = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
    }.getOrNull()?.takeIf { it >= 0 }

    private companion object {
        const val TAG = "LockController"
        const val PROTECTED_TTL_MS = 60_000L
        val NONE = Any()
    }
}
