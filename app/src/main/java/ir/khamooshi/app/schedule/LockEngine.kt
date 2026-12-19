package ir.khamooshi.app.schedule

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** What the engine decided: the lock in force now (or none), and whether storage must be updated. */
data class Evaluation(val lock: ActiveLock?, val changed: Boolean)

/** The next moment the lock state can change by itself. */
sealed interface Edge {
    /** Lock ends at this [android.os.SystemClock.elapsedRealtime] value. */
    data class LockEnds(val elapsedMillis: Long) : Edge

    /** A scheduled night starts at this wall time. */
    data class NightStarts(val wallMillis: Long) : Edge
}

/** Pure schedule logic. No Android calls, so it is fully unit-tested. */
object LockEngine {

    /** The night that starts on [date], or null if that weekday is off (unless [ignoreEnabled]). */
    fun nightWindow(schedule: WeekSchedule, date: LocalDate, zone: ZoneId, ignoreEnabled: Boolean = false): Window? {
        val day = schedule.forDay(date.dayOfWeek)
        if (!day.enabled && !ignoreEnabled) return null
        if (day.startMinute == day.endMinute) return null
        val endDate = if (day.endMinute < day.startMinute) date.plusDays(1) else date
        val start = date.atTime(LocalTime.of(day.startMinute / 60, day.startMinute % 60)).atZone(zone)
        val end = endDate.atTime(LocalTime.of(day.endMinute / 60, day.endMinute % 60)).atZone(zone)
        return Window(start.toInstant().toEpochMilli(), end.toInstant().toEpochMilli(), date)
    }

    /** The scheduled night that covers [nowMillis], if any. Yesterday's night may still be running. */
    fun scheduledWindowAt(schedule: WeekSchedule, nowMillis: Long, zone: ZoneId, enabled: Boolean = true): Window? {
        if (!enabled) return null
        val today = localDate(nowMillis, zone)
        return listOf(today.minusDays(1), today)
            .firstNotNullOfOrNull { d -> nightWindow(schedule, d, zone)?.takeIf { nowMillis in it } }
    }

    /**
     * "Sleep now": a lock from now until the normal end of tonight's night, even if tonight is
     * switched off. Tonight is the first night whose end is still ahead.
     */
    fun sleepNowWindow(schedule: WeekSchedule, nowMillis: Long, zone: ZoneId): Window? {
        val today = localDate(nowMillis, zone)
        return listOf(today.minusDays(1), today, today.plusDays(1))
            .firstNotNullOfOrNull { d ->
                nightWindow(schedule, d, zone, ignoreEnabled = true)?.takeIf { it.endMillis > nowMillis }
            }
            ?.let { Window(nowMillis, it.endMillis, it.night) }
    }

    /**
     * Decides whether a lock is in force.
     * - A stored lock from this boot ends only by elapsed time, so changing the clock does not end it.
     * - After a reboot, the stored wall-clock end time is used and the lock is re-anchored.
     * - Otherwise a scheduled night or a pending "sleep now" starts a new lock.
     */
    fun evaluate(
        schedule: WeekSchedule,
        stored: ActiveLock?,
        sleepNow: Window?,
        clock: ClockSnapshot,
        zone: ZoneId,
        enabled: Boolean = true,
    ): Evaluation {
        if (stored != null) {
            val sameBoot = stored.bootCount != null && stored.bootCount == clock.bootCount
            if (sameBoot) {
                if (clock.elapsedMillis < stored.endElapsedMillis) return Evaluation(stored, changed = false)
            } else if (clock.wallMillis < stored.endWallMillis) {
                val reanchored = stored.copy(
                    endElapsedMillis = clock.elapsedMillis + (stored.endWallMillis - clock.wallMillis),
                    bootCount = clock.bootCount,
                )
                return Evaluation(reanchored, changed = reanchored != stored)
            }
        }
        val window = scheduledWindowAt(schedule, clock.wallMillis, zone, enabled)
            ?: sleepNow?.takeIf { clock.wallMillis in it }
        if (window != null) {
            val lock = ActiveLock(
                night = window.night,
                endWallMillis = window.endMillis,
                endElapsedMillis = clock.elapsedMillis + (window.endMillis - clock.wallMillis),
                bootCount = clock.bootCount,
            )
            return Evaluation(lock, changed = lock != stored)
        }
        return Evaluation(null, changed = stored != null)
    }

    /**
     * The running [lock] made to end at [newEndWallMillis] if that is later (stricter), else null.
     * An earlier end never shortens a running lock (anti-impulse rule). At most 24 hours of extra.
     */
    fun extendedLock(lock: ActiveLock, newEndWallMillis: Long): ActiveLock? {
        val extra = newEndWallMillis - lock.endWallMillis
        if (extra <= 0 || extra > 24 * 60 * 60_000L) return null
        return lock.copy(endWallMillis = newEndWallMillis, endElapsedMillis = lock.endElapsedMillis + extra)
    }

    /** When to wake up next: the end of the current lock, or the start of the next scheduled night. */
    fun nextEdge(
        schedule: WeekSchedule,
        lock: ActiveLock?,
        clock: ClockSnapshot,
        zone: ZoneId,
        enabled: Boolean = true,
    ): Edge? {
        if (lock != null) return Edge.LockEnds(lock.endElapsedMillis)
        return nextNight(schedule, clock.wallMillis, zone, enabled)?.let { Edge.NightStarts(it.startMillis) }
    }

    /** The next scheduled night that has not started yet. */
    fun nextNight(schedule: WeekSchedule, nowMillis: Long, zone: ZoneId, enabled: Boolean = true): Window? {
        if (!enabled) return null
        val today = localDate(nowMillis, zone)
        return (-1L..8L).asSequence()
            .mapNotNull { nightWindow(schedule, today.plusDays(it), zone) }
            .filter { it.startMillis > nowMillis }
            .minByOrNull { it.startMillis }
    }

    private fun localDate(millis: Long, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
}
