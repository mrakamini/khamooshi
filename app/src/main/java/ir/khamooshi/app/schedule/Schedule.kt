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
