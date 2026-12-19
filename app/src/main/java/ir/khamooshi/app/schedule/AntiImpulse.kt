package ir.khamooshi.app.schedule

import java.time.LocalDate
import java.time.ZoneId

/**
 * Anti-impulse rule: changes that make the lock stricter apply at once. Changes that loosen it
 * apply from the next night if made during the lock or within 60 minutes before it.
 */
object AntiImpulse {
    const val GUARD_MINUTES = 60L

    data class Result(val effective: LockConfig, val pending: PendingConfig?) {
        val delayed: Boolean get() = pending != null
    }

    /**
     * The night a loosening change is held back for, or null if it may apply now.
     * During a lock that is the lock's night; shortly before a night, that night.
     */
    fun guardedNight(config: LockConfig, lock: ActiveLock?, nowMillis: Long, zone: ZoneId): LocalDate? {
        if (lock != null) return lock.night
        if (!config.enabled) return null
        val today = java.time.Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        return listOf(today, today.plusDays(1)).firstNotNullOfOrNull { d ->
            LockEngine.nightWindow(config.schedule, d, zone)?.takeIf {
                it.startMillis > nowMillis && it.startMillis - nowMillis <= GUARD_MINUTES * 60_000
            }?.night
        }
    }

    /** Applies [requested]. When guarded, only its stricter parts apply now; the rest waits. */
    fun request(effective: LockConfig, requested: LockConfig, guardedNight: LocalDate?): Result {
        if (guardedNight == null) return Result(requested, null)
        val now = stricterOf(effective, requested)
        val pending = if (requested == now) null else PendingConfig(requested, guardedNight.plusDays(1))
        return Result(now, pending)
    }

    /** A waiting change becomes real once its night has come and no lock is running. */
    fun promote(effective: LockConfig, pending: PendingConfig?, lockActive: Boolean, today: LocalDate): Result =
        if (pending != null && !lockActive && !today.isBefore(pending.fromNight)) Result(pending.config, null)
        else Result(effective, pending)

    fun stricterOf(a: LockConfig, b: LockConfig) = LockConfig(
        enabled = a.enabled || b.enabled,
        schedule = WeekSchedule(
            java.time.DayOfWeek.entries.associateWith { stricterDay(a.schedule.forDay(it), b.schedule.forDay(it)) },
        ),
        apps = a.apps + b.apps,
        waitMinutes = maxOf(a.waitMinutes, b.waitMinutes),
    )

    private fun stricterDay(a: DaySchedule, b: DaySchedule): DaySchedule = when {
        a.enabled && !b.enabled -> a
        !a.enabled && b.enabled -> b
        !a.enabled && !b.enabled -> b
        else -> DaySchedule(
            enabled = true,
            startMinute = if (nightPos(a.startMinute) <= nightPos(b.startMinute)) a.startMinute else b.startMinute,
            endMinute = if (nightPos(a.endMinute) >= nightPos(b.endMinute)) a.endMinute else b.endMinute,
        )
    }

    /** Position within a night counted from noon, so 23:30 comes before 06:30. */
    private fun nightPos(minute: Int) = (minute - 12 * 60 + 1440) % 1440
}
