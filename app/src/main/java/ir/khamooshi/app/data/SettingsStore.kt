package ir.khamooshi.app.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ir.khamooshi.app.schedule.ActiveLock
import ir.khamooshi.app.schedule.DayScheduleCodec
import ir.khamooshi.app.schedule.DaySchedule
import ir.khamooshi.app.schedule.WeekSchedule
import ir.khamooshi.app.schedule.Window
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalDate

data class AppSettings(
    val schedule: WeekSchedule = WeekSchedule.DEFAULT,
    val selectedApps: Set<String> = emptySet(),
    val sleepNow: Window? = null,
    val activeLock: ActiveLock? = null,
)

// A corrupt file is replaced with empty settings: nothing is selected, so nothing is blocked (fail open).
private val Context.dataStore by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class SettingsStore(private val context: Context) {

    val settings: Flow<AppSettings> = context.dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { read(it) }

    suspend fun setSelectedApps(apps: Set<String>) = context.dataStore.edit { it[SELECTED] = apps }

    suspend fun setDay(day: DayOfWeek, schedule: DaySchedule) =
        context.dataStore.edit { it[dayKey(day)] = DayScheduleCodec.encode(schedule) }

    suspend fun setSleepNow(window: Window) = context.dataStore.edit {
        it[SLEEP_START] = window.startMillis
        it[SLEEP_END] = window.endMillis
        it[SLEEP_NIGHT] = window.night.toEpochDay()
    }

    suspend fun setActiveLock(lock: ActiveLock?) = context.dataStore.edit {
        if (lock == null) {
            it.remove(LOCK_NIGHT); it.remove(LOCK_END_WALL); it.remove(LOCK_END_ELAPSED); it.remove(LOCK_BOOT)
        } else {
            it[LOCK_NIGHT] = lock.night.toEpochDay()
            it[LOCK_END_WALL] = lock.endWallMillis
            it[LOCK_END_ELAPSED] = lock.endElapsedMillis
            if (lock.bootCount != null) it[LOCK_BOOT] = lock.bootCount else it.remove(LOCK_BOOT)
        }
    }

    private fun read(p: Preferences): AppSettings {
        val schedule = WeekSchedule(
            DayOfWeek.entries.associateWith { DayScheduleCodec.decode(p[dayKey(it)]) ?: DaySchedule() },
        )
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
        return AppSettings(schedule, p[SELECTED].orEmpty(), sleepNow, lock)
    }

    private companion object {
        val SELECTED = stringSetPreferencesKey("selected_apps")
        val SLEEP_START = longPreferencesKey("sleep_now_start")
        val SLEEP_END = longPreferencesKey("sleep_now_end")
        val SLEEP_NIGHT = longPreferencesKey("sleep_now_night")
        val LOCK_NIGHT = longPreferencesKey("lock_night")
        val LOCK_END_WALL = longPreferencesKey("lock_end_wall")
        val LOCK_END_ELAPSED = longPreferencesKey("lock_end_elapsed")
        val LOCK_BOOT = intPreferencesKey("lock_boot_count")
        fun dayKey(day: DayOfWeek) = stringPreferencesKey("day_${day.value}")
    }
}
