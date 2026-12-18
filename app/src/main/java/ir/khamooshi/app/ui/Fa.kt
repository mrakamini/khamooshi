package ir.khamooshi.app.ui

import java.time.DayOfWeek

/** Persian text helpers: digits, times, durations and weekday names. */
object Fa {
    private const val FA_DIGITS = "۰۱۲۳۴۵۶۷۸۹"

    fun digits(text: String): String = buildString(text.length) {
        text.forEach { c -> append(if (c in '0'..'9') FA_DIGITS[c - '0'] else c) }
    }

    fun digits(n: Int): String = digits(n.toString())

    /** 23:30 → "۲۳:۳۰" */
    fun clock(hour: Int, minute: Int): String = digits("%02d:%02d".format(hour, minute))

    fun clock(minuteOfDay: Int): String = clock(minuteOfDay / 60, minuteOfDay % 60)

    /** 6:30 → "۶:۳۰" (no leading zero, for sentences). */
    fun shortClock(hour: Int, minute: Int): String = digits("%d:%02d".format(hour, minute))

    /** Part of the day, informal: صبح، ظهر، عصر، شب. */
    fun partOfDay(hour: Int): String = when (hour) {
        in 5..11 -> "صبح"
        in 12..13 -> "ظهر"
        in 14..18 -> "عصر"
        else -> "شب"
    }

    /** 348 → "۵ ساعت و ۴۸ دقیقه" */
    fun duration(totalMinutes: Long): String {
        val m = totalMinutes.coerceAtLeast(0)
        val h = m / 60
        val r = m % 60
        return when {
            h == 0L -> "${digits(r.toString())} دقیقه"
            r == 0L -> "${digits(h.toString())} ساعت"
            else -> "${digits(h.toString())} ساعت و ${digits(r.toString())} دقیقه"
        }
    }

    fun dayName(day: DayOfWeek): String = when (day) {
        DayOfWeek.SATURDAY -> "شنبه"
        DayOfWeek.SUNDAY -> "یکشنبه"
        DayOfWeek.MONDAY -> "دوشنبه"
        DayOfWeek.TUESDAY -> "سه‌شنبه"
        DayOfWeek.WEDNESDAY -> "چهارشنبه"
        DayOfWeek.THURSDAY -> "پنجشنبه"
        DayOfWeek.FRIDAY -> "جمعه"
    }
}
