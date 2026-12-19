package ir.khamooshi.app.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ir.khamooshi.app.schedule.ActiveLock
import ir.khamooshi.app.sound.SleepSoundKind
import ir.khamooshi.app.schedule.LockConfig
import ir.khamooshi.app.schedule.PendingConfig
import ir.khamooshi.app.schedule.TempUnlock
import ir.khamooshi.app.schedule.WeekScheduleCodec
import ir.khamooshi.app.schedule.Window
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.time.LocalDate

data class AppSettings(
    val effective: LockConfig = LockConfig(),
    val pending: PendingConfig? = null,
    val sleepNow: Window? = null,
    val activeLock: ActiveLock? = null,
    val tempUnlock: TempUnlock? = null,
    val onboardingDone: Boolean = false,
    val warned30Night: LocalDate? = null,
    val warned5Night: LocalDate? = null,
    val sound: SoundPrefs = SoundPrefs(),
) {
    /** What the user asked for, including changes still waiting for the next night. */
    val desired: LockConfig get() = pending?.config ?: effective
}

/** Sleep sound choices. Not part of the lock, so they change at once. */
data class SoundPrefs(
    val kind: SleepSoundKind = SleepSoundKind.RAIN,
    val auto: Boolean = true,
    val timerMinutes: Int = 60,
    /** The night the user stopped the sound, so it does not start again by itself that night. */
    val stoppedNight: LocalDate? = null,
) {
    companion object {
        val TIMER_CHOICES = listOf(30, 60, 120, 0) // 0 = until the lock ends
    }
}

// A corrupt file is replaced with empty settings: nothing is selected, so nothing is blocked (fail open).
private val Context.dataStore by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class SettingsStore(private val context: Context) {

    val settings: Flow<AppSettings> = context.dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { read(it) }

    suspend fun setConfig(effective: LockConfig, pending: PendingConfig?) = context.dataStore.edit {
        writeConfig(it, effective, ENABLED, WEEK, APPS, WAIT)
        if (pending == null) {
            listOf(P_ENABLED, P_WEEK, P_APPS, P_WAIT, P_FROM).forEach { k -> it.remove(k) }
        } else {
            writeConfig(it, pending.config, P_ENABLED, P_WEEK, P_APPS, P_WAIT)
            it[P_FROM] = pending.fromNight.toEpochDay()
        }
    }

    suspend fun setSleepNow(window: Window) = context.dataStore.edit {
        it[SLEEP_START] = window.startMillis
        it[SLEEP_END] = window.endMillis
        it[SLEEP_NIGHT] = window.night.toEpochDay()
    }

    suspend fun setActiveLock(lock: ActiveLock?) = context.dataStore.edit {
        if (lock == null) {
            listOf(LOCK_NIGHT, LOCK_END_WALL, LOCK_END_ELAPSED, LOCK_BOOT).forEach { k -> it.remove(k) }
        } else {
            it[LOCK_NIGHT] = lock.night.toEpochDay()
            it[LOCK_END_WALL] = lock.endWallMillis
            it[LOCK_END_ELAPSED] = lock.endElapsedMillis
            if (lock.bootCount != null) it[LOCK_BOOT] = lock.bootCount else it.remove(LOCK_BOOT)
        }
    }

    suspend fun setTempUnlock(unlock: TempUnlock?) = context.dataStore.edit {
        if (unlock == null) {
            listOf(U_PKG, U_END_WALL, U_END_ELAPSED, U_BOOT, U_WARNED).forEach { k -> it.remove(k) }
        } else {
            it[U_PKG] = unlock.packageName
            it[U_END_WALL] = unlock.endWallMillis
            it[U_END_ELAPSED] = unlock.endElapsedMillis
            if (unlock.bootCount != null) it[U_BOOT] = unlock.bootCount else it.remove(U_BOOT)
            it[U_WARNED] = unlock.warned
        }
    }

    suspend fun setSound(prefs: SoundPrefs) = context.dataStore.edit {
        it[S_KIND] = prefs.kind.name
        it[S_AUTO] = prefs.auto
        it[S_TIMER] = prefs.timerMinutes
        if (prefs.stoppedNight != null) it[S_STOPPED] = prefs.stoppedNight.toEpochDay() else it.remove(S_STOPPED)
    }

    suspend fun setOnboardingDone() = context.dataStore.edit { it[ONBOARDED] = true }

    suspend fun setWarned(minutes: Int, night: LocalDate) = context.dataStore.edit {
        it[if (minutes == 30) WARNED_30 else WARNED_5] = night.toEpochDay()
    }

    private fun writeConfig(
        p: MutablePreferences,
        c: LockConfig,
        enabled: Preferences.Key<Boolean>,
        week: Preferences.Key<String>,
        apps: Preferences.Key<Set<String>>,
        wait: Preferences.Key<Int>,
    ) {
        p[enabled] = c.enabled
        p[week] = WeekScheduleCodec.encode(c.schedule)
        p[apps] = c.apps
        p[wait] = c.waitMinutes
    }

    private fun readWait(v: Int?) = v?.takeIf { it in 1..60 } ?: LockConfig.DEFAULT_WAIT

    private fun read(p: Preferences): AppSettings {
        val effective = LockConfig(p[ENABLED] ?: true, WeekScheduleCodec.decode(p[WEEK]), p[APPS].orEmpty(), readWait(p[WAIT]))
        val pending = runCatching {
            val from = p[P_FROM] ?: return@runCatching null
            PendingConfig(
                LockConfig(
                    p[P_ENABLED] ?: true, WeekScheduleCodec.decode(p[P_WEEK]), p[P_APPS].orEmpty(), readWait(p[P_WAIT]),
                ),
                LocalDate.ofEpochDay(from),
            )
        }.getOrNull()
        val sleepNow = runCatching {
            val start = p[SLEEP_START]; val end = p[SLEEP_END]; val night = p[SLEEP_NIGHT]
            if (start != null && end != null && night != null && end > start) {
                Window(start, end, LocalDate.ofEpochDay(night))
            } else null
        }.getOrNull()
        val lock = runCatching {
            val night = p[LOCK_NIGHT]; val wall = p[LOCK_END_WALL]; val elapsed = p[LOCK_END_ELAPSED]
            if (night != null && wall != null && elapsed != null) {
                ActiveLock(LocalDate.ofEpochDay(night), wall, elapsed, p[LOCK_BOOT])
            } else null
        }.getOrNull()
        val unlock = runCatching {
            val pkg = p[U_PKG]; val wall = p[U_END_WALL]; val elapsed = p[U_END_ELAPSED]
            if (pkg != null && wall != null && elapsed != null) {
                TempUnlock(pkg, wall, elapsed, p[U_BOOT], p[U_WARNED] ?: false)
            } else null
        }.getOrNull()
        return AppSettings(
            effective = effective,
            pending = pending,
            sleepNow = sleepNow,
            activeLock = lock,
            tempUnlock = unlock,
            onboardingDone = p[ONBOARDED] ?: false,
            warned30Night = p[WARNED_30]?.let { runCatching { LocalDate.ofEpochDay(it) }.getOrNull() },
            warned5Night = p[WARNED_5]?.let { runCatching { LocalDate.ofEpochDay(it) }.getOrNull() },
            sound = SoundPrefs(
                kind = p[S_KIND]?.let { runCatching { SleepSoundKind.valueOf(it) }.getOrNull() } ?: SleepSoundKind.RAIN,
                auto = p[S_AUTO] ?: true,
                timerMinutes = p[S_TIMER]?.takeIf { it in SoundPrefs.TIMER_CHOICES } ?: 60,
                stoppedNight = p[S_STOPPED]?.let { runCatching { LocalDate.ofEpochDay(it) }.getOrNull() },
            ),
        )
    }

    private companion object {
        val ENABLED = booleanPreferencesKey("enabled")
        val WEEK = stringPreferencesKey("week")
        val APPS = stringSetPreferencesKey("selected_apps")
        val P_ENABLED = booleanPreferencesKey("pending_enabled")
        val P_WEEK = stringPreferencesKey("pending_week")
        val P_APPS = stringSetPreferencesKey("pending_apps")
        val S_KIND = stringPreferencesKey("sound_kind")
        val S_AUTO = booleanPreferencesKey("sound_auto")
        val S_TIMER = intPreferencesKey("sound_timer")
        val S_STOPPED = longPreferencesKey("sound_stopped_night")
        val WAIT = intPreferencesKey("wait_minutes")
        val P_WAIT = intPreferencesKey("pending_wait_minutes")
        val P_FROM = longPreferencesKey("pending_from_night")
        val SLEEP_START = longPreferencesKey("sleep_now_start")
        val SLEEP_END = longPreferencesKey("sleep_now_end")
        val SLEEP_NIGHT = longPreferencesKey("sleep_now_night")
        val LOCK_NIGHT = longPreferencesKey("lock_night")
        val LOCK_END_WALL = longPreferencesKey("lock_end_wall")
        val LOCK_END_ELAPSED = longPreferencesKey("lock_end_elapsed")
        val LOCK_BOOT = intPreferencesKey("lock_boot_count")
        val U_PKG = stringPreferencesKey("unlock_package")
        val U_END_WALL = longPreferencesKey("unlock_end_wall")
        val U_END_ELAPSED = longPreferencesKey("unlock_end_elapsed")
        val U_BOOT = intPreferencesKey("unlock_boot_count")
        val U_WARNED = booleanPreferencesKey("unlock_warned")
        val ONBOARDED = booleanPreferencesKey("onboarding_done")
        val WARNED_30 = longPreferencesKey("warned_30_night")
        val WARNED_5 = longPreferencesKey("warned_5_night")
    }
}
