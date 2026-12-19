package ir.khamooshi.app.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class LockEngineTest {
    private val tehran = ZoneId.of("Asia/Tehran")
    private val default = WeekSchedule.DEFAULT

    // 2026-12-19 is a Saturday.
    private val saturday = LocalDate.of(2026, 12, 19)

    private fun at(date: LocalDate, h: Int, m: Int, zone: ZoneId = tehran) =
        LocalDateTime.of(date, java.time.LocalTime.of(h, m)).atZone(zone).toInstant().toEpochMilli()

    private fun clock(wall: Long, elapsed: Long = 1_000_000L, boot: Int? = 7) = ClockSnapshot(wall, elapsed, boot)

    // ---- Windows crossing midnight ----

    @Test fun `night crossing midnight covers the early morning of the next day`() {
        val w = LockEngine.scheduledWindowAt(default, at(saturday.plusDays(1), 2, 0), tehran)
        assertNotNull(w)
        assertEquals(saturday, w!!.night) // the night belongs to the day it started on
        assertEquals(at(saturday, 23, 30), w.startMillis)
        assertEquals(at(saturday.plusDays(1), 6, 30), w.endMillis)
    }

    @Test fun `window edges are start inclusive and end exclusive`() {
        assertNull(LockEngine.scheduledWindowAt(default, at(saturday, 23, 29), tehran))
        assertNotNull(LockEngine.scheduledWindowAt(default, at(saturday, 23, 30), tehran))
        assertNotNull(LockEngine.scheduledWindowAt(default, at(saturday.plusDays(1), 6, 29), tehran))
        assertNull(LockEngine.scheduledWindowAt(default, at(saturday.plusDays(1), 6, 30), tehran))
    }

    @Test fun `window that does not cross midnight`() {
        val s = default.with(DayOfWeek.SATURDAY, DaySchedule(true, 0, 5 * 60))
        assertNotNull(LockEngine.scheduledWindowAt(s, at(saturday, 3, 0), tehran))
        assertNull(LockEngine.scheduledWindowAt(s, at(saturday, 23, 45), tehran))
    }

    // ---- Per-weekday schedules ----

    @Test fun `disabled night only frees that night`() {
        val s = default.with(DayOfWeek.SATURDAY, DaySchedule(enabled = false))
        assertNull(LockEngine.scheduledWindowAt(s, at(saturday.plusDays(1), 2, 0), tehran))
        // Friday night still runs into Saturday morning.
        assertNotNull(LockEngine.scheduledWindowAt(s, at(saturday, 2, 0), tehran))
        // Sunday night still runs.
        assertNotNull(LockEngine.scheduledWindowAt(s, at(saturday.plusDays(1), 23, 45), tehran))
    }

    @Test fun `each weekday uses its own times and the morning follows the night it started on`() {
        val s = default
            .with(DayOfWeek.THURSDAY, DaySchedule(true, 1 * 60, 9 * 60))
            .with(DayOfWeek.FRIDAY, DaySchedule(true, 22 * 60, 5 * 60))
        val thursday = saturday.minusDays(2)
        // Thursday 08:00 belongs to Thursday's own 01:00-09:00 night.
        assertEquals(thursday, LockEngine.scheduledWindowAt(s, at(thursday, 8, 0), tehran)?.night)
        // Friday 22:30 is Friday's night; Saturday 05:30 is past Friday's 05:00 end.
        assertEquals(thursday.plusDays(1), LockEngine.scheduledWindowAt(s, at(thursday.plusDays(1), 22, 30), tehran)?.night)
        assertNull(LockEngine.scheduledWindowAt(s, at(saturday, 5, 30), tehran))
    }

    @Test fun `week order starts on Saturday`() {
        assertEquals(DayOfWeek.SATURDAY, WeekSchedule.WEEK_ORDER.first())
        assertEquals(DayOfWeek.FRIDAY, WeekSchedule.WEEK_ORDER.last())
        assertEquals(7, WeekSchedule.WEEK_ORDER.toSet().size)
    }

    // ---- Sleep now ----

    @Test fun `sleep now in the evening ends at tonight's normal end`() {
        val now = at(saturday, 21, 10)
        val w = LockEngine.sleepNowWindow(default, now, tehran)!!
        assertEquals(now, w.startMillis)
        assertEquals(at(saturday.plusDays(1), 6, 30), w.endMillis)
        assertEquals(saturday, w.night)
    }

    @Test fun `sleep now works even if tonight is switched off`() {
        val s = default.with(DayOfWeek.SATURDAY, DaySchedule(enabled = false))
        val w = LockEngine.sleepNowWindow(s, at(saturday, 22, 0), tehran)!!
        assertEquals(at(saturday.plusDays(1), 6, 30), w.endMillis)
    }

    @Test fun `sleep now after midnight ends this morning`() {
        val now = at(saturday, 1, 0)
        val w = LockEngine.sleepNowWindow(default, now, tehran)!!
        assertEquals(at(saturday, 6, 30), w.endMillis)
    }

    @Test fun `pending sleep now starts a lock that ends at the normal end`() {
        val now = at(saturday, 21, 10)
        val sleep = LockEngine.sleepNowWindow(default, now, tehran)
        val e = LockEngine.evaluate(default, null, sleep, clock(now), tehran)
        assertNotNull(e.lock)
        assertTrue(e.changed)
        assertEquals(at(saturday.plusDays(1), 6, 30), e.lock!!.endWallMillis)
    }

    // ---- Clock changes during a lock ----

    @Test fun `moving the clock forward does not end the lock`() {
        val start = at(saturday, 23, 40)
        val lock = LockEngine.evaluate(default, null, null, clock(start, elapsed = 10_000), tehran).lock!!
        // User jumps the clock to 08:00, but only 5 real minutes have passed.
        val e = LockEngine.evaluate(default, lock, null, clock(at(saturday.plusDays(1), 8, 0), elapsed = 10_000 + 300_000), tehran)
        assertEquals(lock, e.lock)
        assertFalse(e.changed)
    }

    @Test fun `lock ends when real time has passed, whatever the clock says`() {
        val start = at(saturday, 23, 40)
        val lock = LockEngine.evaluate(default, null, null, clock(start, elapsed = 10_000), tehran).lock!!
        val realEnd = lock.endElapsedMillis
        // Clock moved back to 20:00 but the real night has passed: the stored lock is over,
        // and 20:00 is outside the schedule, so nothing is locked.
        val e = LockEngine.evaluate(default, lock, null, clock(at(saturday.plusDays(1), 20, 0), elapsed = realEnd + 1), tehran)
        assertNull(e.lock)
        assertTrue(e.changed)
    }

    @Test fun `changing the time zone does not end the lock`() {
        val start = at(saturday, 23, 40)
        val lock = LockEngine.evaluate(default, null, null, clock(start), tehran).lock!!
        val e = LockEngine.evaluate(default, lock, null, clock(start + 60_000, elapsed = 1_060_000), ZoneId.of("UTC"))
        assertEquals(lock, e.lock)
    }

    @Test fun `after a reboot the lock is recomputed from the stored end time`() {
        val start = at(saturday, 23, 40)
        val lock = LockEngine.evaluate(default, null, null, clock(start, elapsed = 5_000_000, boot = 7), tehran).lock!!
        val afterBoot = at(saturday.plusDays(1), 2, 0)
        val e = LockEngine.evaluate(default, lock, null, clock(afterBoot, elapsed = 60_000, boot = 8), tehran)
        assertTrue(e.changed)
        assertEquals(lock.endWallMillis, e.lock!!.endWallMillis)
        assertEquals(60_000 + (lock.endWallMillis - afterBoot), e.lock!!.endElapsedMillis)
        assertEquals(8, e.lock!!.bootCount)
    }

    @Test fun `after a reboot past the end time the lock is over`() {
        val lock = ActiveLock(saturday, at(saturday.plusDays(1), 6, 30), 9_999_999, 7)
        val e = LockEngine.evaluate(default, lock, null, clock(at(saturday.plusDays(1), 7, 0), elapsed = 1_000, boot = 8), tehran)
        assertNull(e.lock)
    }

    @Test fun `schedule loosened during a lock does not end the stored lock`() {
        val start = at(saturday, 23, 40)
        val lock = LockEngine.evaluate(default, null, null, clock(start), tehran).lock!!
        val off = default.with(DayOfWeek.SATURDAY, DaySchedule(enabled = false))
        assertEquals(lock, LockEngine.evaluate(off, lock, null, clock(start + 1000, elapsed = 1_001_000), tehran).lock)
    }

    // ---- Next edge ----

    @Test fun `next edge is the lock end while locked and the next start otherwise`() {
        val lock = ActiveLock(saturday, 0, 42, 7)
        assertEquals(Edge.LockEnds(42), LockEngine.nextEdge(default, lock, clock(0), tehran))
        assertEquals(
            Edge.NightStarts(at(saturday, 23, 30)),
            LockEngine.nextEdge(default, null, clock(at(saturday, 12, 0)), tehran),
        )
    }

    @Test fun `next edge skips disabled nights`() {
        val s = default.with(DayOfWeek.SATURDAY, DaySchedule(enabled = false))
        assertEquals(
            Edge.NightStarts(at(saturday.plusDays(1), 23, 30)),
            LockEngine.nextEdge(s, null, clock(at(saturday, 12, 0)), tehran),
        )
    }

    @Test fun `all nights off means no edge`() {
        val off = WeekSchedule(DayOfWeek.entries.associateWith { DaySchedule(enabled = false) })
        assertNull(LockEngine.nextEdge(off, null, clock(at(saturday, 12, 0)), tehran))
    }

    // ---- Changing the end time while a lock runs ----

    @Test fun `a later end extends the running lock by the same amount on both clocks`() {
        val lock = ActiveLock(saturday, at(saturday.plusDays(1), 5, 30), 5_000_000L, 7)
        val longer = LockEngine.extendedLock(lock, at(saturday.plusDays(1), 6, 30))!!
        assertEquals(at(saturday.plusDays(1), 6, 30), longer.endWallMillis)
        assertEquals(5_000_000L + 60 * 60_000L, longer.endElapsedMillis)
    }

    @Test fun `an earlier end never shortens the running lock`() {
        val lock = ActiveLock(saturday, at(saturday.plusDays(1), 6, 30), 5_000_000L, 7)
        assertNull(LockEngine.extendedLock(lock, at(saturday.plusDays(1), 5, 30)))
        assertNull(LockEngine.extendedLock(lock, lock.endWallMillis))
    }
}
