package ir.khamooshi.app.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class AntiImpulseTest {
    private val zone = ZoneId.of("Asia/Tehran")
    private val saturday = LocalDate.of(2026, 12, 19)
    private val base = LockConfig(apps = setOf("insta", "tg"))
    private fun at(d: LocalDate, h: Int, m: Int) =
        LocalDateTime.of(d, LocalTime.of(h, m)).atZone(zone).toInstant().toEpochMilli()

    @Test fun `no guard in the afternoon, so loosening applies now`() {
        assertNull(AntiImpulse.guardedNight(base, null, at(saturday, 15, 0), zone))
        val r = AntiImpulse.request(base, base.copy(apps = setOf("insta")), null)
        assertFalse(r.delayed)
        assertEquals(setOf("insta"), r.effective.apps)
    }

    @Test fun `guarded within 60 minutes before the lock and during it`() {
        assertEquals(saturday, AntiImpulse.guardedNight(base, null, at(saturday, 22, 31), zone))
        assertNull(AntiImpulse.guardedNight(base, null, at(saturday, 22, 29), zone))
        val lock = ActiveLock(saturday, 0, 0, 1)
        assertEquals(saturday, AntiImpulse.guardedNight(base, lock, at(saturday.plusDays(1), 2, 0), zone))
    }

    @Test fun `guard does not apply when the app is switched off`() {
        assertNull(AntiImpulse.guardedNight(base.copy(enabled = false), null, at(saturday, 23, 0), zone))
    }

    @Test fun `removing an app while guarded waits for the next night`() {
        val r = AntiImpulse.request(base, base.copy(apps = setOf("insta")), saturday)
        assertTrue(r.delayed)
        assertEquals(setOf("insta", "tg"), r.effective.apps)
        assertEquals(saturday.plusDays(1), r.pending!!.fromNight)
        assertEquals(setOf("insta"), r.pending!!.config.apps)
    }

    @Test fun `adding an app while guarded applies now`() {
        val r = AntiImpulse.request(base, base.copy(apps = base.apps + "yt"), saturday)
        assertFalse(r.delayed)
        assertTrue("yt" in r.effective.apps)
    }

    @Test fun `later start and earlier end wait, earlier start and later end apply now`() {
        val later = base.copy(schedule = base.schedule.with(DayOfWeek.SATURDAY, DaySchedule(true, 0, 5 * 60)))
        val r1 = AntiImpulse.request(base, later, saturday)
        assertTrue(r1.delayed)
        assertEquals(DaySchedule(), r1.effective.schedule.forDay(DayOfWeek.SATURDAY))

        val earlier = base.copy(schedule = base.schedule.with(DayOfWeek.SATURDAY, DaySchedule(true, 22 * 60, 8 * 60)))
        val r2 = AntiImpulse.request(base, earlier, saturday)
        assertFalse(r2.delayed)
        assertEquals(22 * 60, r2.effective.schedule.forDay(DayOfWeek.SATURDAY).startMinute)
    }

    @Test fun `mixed change applies the stricter half now and the rest later`() {
        // Earlier start (stricter) but earlier end (looser).
        val mixed = base.copy(schedule = base.schedule.with(DayOfWeek.SATURDAY, DaySchedule(true, 22 * 60, 5 * 60)))
        val r = AntiImpulse.request(base, mixed, saturday)
        assertTrue(r.delayed)
        val now = r.effective.schedule.forDay(DayOfWeek.SATURDAY)
        assertEquals(22 * 60, now.startMinute)
        assertEquals(6 * 60 + 30, now.endMinute)
    }

    @Test fun `disabling tonight or the whole app while guarded waits`() {
        val off = base.copy(schedule = base.schedule.with(DayOfWeek.SATURDAY, DaySchedule(enabled = false)))
        assertTrue(AntiImpulse.request(base, off, saturday).delayed)
        val r = AntiImpulse.request(base, base.copy(enabled = false), saturday)
        assertTrue(r.delayed)
        assertTrue(r.effective.enabled)
    }

    @Test fun `pending change is promoted only after its night and outside a lock`() {
        val pending = PendingConfig(base.copy(apps = setOf("insta")), saturday.plusDays(1))
        assertTrue(AntiImpulse.promote(base, pending, lockActive = false, today = saturday).delayed)
        assertTrue(AntiImpulse.promote(base, pending, lockActive = true, today = saturday.plusDays(1)).delayed)
        val r = AntiImpulse.promote(base, pending, lockActive = false, today = saturday.plusDays(1))
        assertFalse(r.delayed)
        assertEquals(setOf("insta"), r.effective.apps)
    }

    @Test fun `undoing a pending loosening clears it`() {
        val first = AntiImpulse.request(base, base.copy(apps = setOf("insta")), saturday)
        val undo = AntiImpulse.request(first.effective, base, saturday)
        assertFalse(undo.delayed)
        assertEquals(base, undo.effective)
    }

    @Test fun `week schedule codec round trip and fallback`() {
        val w = base.schedule.with(DayOfWeek.FRIDAY, DaySchedule(false, 60, 300))
        assertEquals(w, WeekScheduleCodec.decode(WeekScheduleCodec.encode(w)))
        assertEquals(WeekSchedule.DEFAULT, WeekScheduleCodec.decode("garbage"))
    }

    @Test fun `disabled app has no scheduled lock and no next night`() {
        assertNull(LockEngine.scheduledWindowAt(base.schedule, at(saturday, 23, 45), zone, enabled = false))
        assertNull(LockEngine.nextNight(base.schedule, at(saturday, 12, 0), zone, enabled = false))
    }

    @Test fun `a shorter emergency wait while guarded waits for the next night`() {
        val night = LocalDate.of(2026, 12, 19)
        val r = AntiImpulse.request(base, base.copy(waitMinutes = 1), night)
        assertEquals(5, r.effective.waitMinutes)
        assertEquals(1, r.pending!!.config.waitMinutes)
        assertEquals(night.plusDays(1), r.pending!!.fromNight)
    }

    @Test fun `a longer emergency wait applies at once`() {
        val r = AntiImpulse.request(base, base.copy(waitMinutes = 10), LocalDate.of(2026, 12, 19))
        assertEquals(10, r.effective.waitMinutes)
        assertNull(r.pending)
    }
}
