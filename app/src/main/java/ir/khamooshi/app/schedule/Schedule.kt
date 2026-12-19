package ir.khamooshi.app.schedule

import java.time.DayOfWeek
import java.time.LocalDate

/** One weekday's night. Minutes are counted from midnight, 0..1439. */
data class DaySchedule(
    val enabled: Boolean = true,
    val startMinute: Int = DEFAULT_START,
    val endMinute: Int = DEFAULT_END,
) {
    companion object {
        const val DEFAULT_START = 23 * 60 + 30
        const val DEFAULT_END = 6 * 60 + 30
    }
}

data class WeekSchedule(val days: Map<DayOfWeek, DaySchedule>) {
    fun forDay(day: DayOfWeek): DaySchedule = days[day] ?: DaySchedule()

    fun with(day: DayOfWeek, schedule: DaySchedule) = WeekSchedule(days + (day to schedule))

    companion object {
        val DEFAULT = WeekSchedule(DayOfWeek.entries.associateWith { DaySchedule() })

        /** The week starts on Saturday. */
        val WEEK_ORDER: List<DayOfWeek> = listOf(
            DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
        )
    }
}

/** A lock window in wall-clock time. [night] is the date the night started on. */
data class Window(val startMillis: Long, val endMillis: Long, val night: LocalDate) {
    operator fun contains(millis: Long) = millis in startMillis until endMillis
}

/**
 * A lock that has begun. While the phone has not rebooted, [endElapsedMillis] decides when it ends,
 * so moving the system clock cannot end it. After a reboot it is re-anchored from [endWallMillis].
 */
data class ActiveLock(
    val night: LocalDate,
    val endWallMillis: Long,
    val endElapsedMillis: Long,
    val bootCount: Int?,
)

/** Wall time, time since boot, and which boot this is (null if the system does not say). */
data class ClockSnapshot(val wallMillis: Long, val elapsedMillis: Long, val bootCount: Int?)

/** Everything that decides what gets locked. */
data class LockConfig(
    val enabled: Boolean = true,
    val schedule: WeekSchedule = WeekSchedule.DEFAULT,
    val apps: Set<String> = emptySet(),
    /** Wait before the first emergency unlock of a night, in minutes. Later ones double. */
    val waitMinutes: Int = DEFAULT_WAIT,
) {
    companion object {
        const val DEFAULT_WAIT = 5
        val WAIT_CHOICES = listOf(1, 2, 3, 5, 10)
    }
}

/** A loosening change waiting for [fromNight] (anti-impulse rule). */
data class PendingConfig(val config: LockConfig, val fromNight: LocalDate)

/** One app opened by an emergency unlock, until the end time. Same clock rules as [ActiveLock]. */
data class TempUnlock(
    val packageName: String,
    val endWallMillis: Long,
    val endElapsedMillis: Long,
    val bootCount: Int?,
    val warned: Boolean = false,
) {
    fun isActive(clock: ClockSnapshot): Boolean =
        if (bootCount != null && bootCount == clock.bootCount) clock.elapsedMillis < endElapsedMillis
        else clock.wallMillis < endWallMillis

    fun remainingMillis(clock: ClockSnapshot): Long =
        if (bootCount != null && bootCount == clock.bootCount) endElapsedMillis - clock.elapsedMillis
        else endWallMillis - clock.wallMillis
}

/** Text form used in storage: "enabled,start,end", for example "1,1410,390". */
object DayScheduleCodec {
    fun encode(d: DaySchedule) = "${if (d.enabled) 1 else 0},${d.startMinute},${d.endMinute}"

    /** Unreadable text gives null, so the caller falls back to the default. */
    fun decode(text: String?): DaySchedule? {
        val parts = text?.split(',') ?: return null
        if (parts.size != 3) return null
        val enabled = when (parts[0]) { "1" -> true; "0" -> false; else -> return null }
        val start = parts[1].toIntOrNull()?.takeIf { it in 0 until 1440 } ?: return null
        val end = parts[2].toIntOrNull()?.takeIf { it in 0 until 1440 } ?: return null
        return DaySchedule(enabled, start, end)
    }
}

/** Whole week in one string: "6=1,1410,390;7=1,1410,390;...". Missing days use the default. */
object WeekScheduleCodec {
    fun encode(w: WeekSchedule): String =
        java.time.DayOfWeek.entries.joinToString(";") { "${it.value}=${DayScheduleCodec.encode(w.forDay(it))}" }

    fun decode(text: String?): WeekSchedule {
        val parsed = text.orEmpty().split(';').mapNotNull { part ->
            val (k, v) = part.split('=', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
            val day = k.toIntOrNull()?.takeIf { it in 1..7 }?.let { DayOfWeek.of(it) } ?: return@mapNotNull null
            DayScheduleCodec.decode(v)?.let { day to it }
        }.toMap()
        return WeekSchedule(DayOfWeek.entries.associateWith { parsed[it] ?: DaySchedule() })
    }
}
