package ir.khamooshi.app.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DayScheduleCodecTest {
    @Test fun `round trip`() {
        val d = DaySchedule(false, 22 * 60, 7 * 60 + 15)
        assertEquals(d, DayScheduleCodec.decode(DayScheduleCodec.encode(d)))
    }

    @Test fun `unreadable text gives null so defaults are used`() {
        listOf(null, "", "1,2", "x,1,2", "1,2000,3", "1,10,-1").forEach { assertNull(DayScheduleCodec.decode(it)) }
    }
}
