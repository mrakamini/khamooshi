package ir.khamooshi.app.report

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class NightStatsTest {
    private val d = LocalDate.of(2026, 12, 19)
    private fun night(back: Long, unlocks: Int = 0, finished: Boolean = true) =
        NightSummary(d.minusDays(back), 0, 7 * 3_600_000L, if (finished) 7 * 3_600_000L else null, 2, unlocks)

    @Test fun `streak counts finished nights without unlocks`() {
        assertEquals(3, NightStats.streak(listOf(night(0), night(1), night(2), night(3, unlocks = 1), night(4))))
    }

    @Test fun `an unlock tonight ends the streak at once`() {
        assertEquals(0, NightStats.streak(listOf(night(0, unlocks = 1, finished = false), night(1), night(2))))
    }

    @Test fun `running night without unlock is not counted yet`() {
        assertEquals(2, NightStats.streak(listOf(night(0, finished = false), night(1), night(2))))
    }

    @Test fun `quiet minutes subtract 10 minutes per unlock`() {
        assertEquals(420, NightStats.quietMinutes(night(0)))
        assertEquals(400, NightStats.quietMinutes(night(0, unlocks = 2)))
    }

    @Test fun `last seven nights, oldest first, with gaps`() {
        val seven = NightStats.lastSeven(listOf(night(0), night(2, unlocks = 1)), d)
        assertEquals(7, seven.size)
        assertEquals(d.minusDays(6), seven.first().first)
        assertEquals(NightLook.QUIET, seven.last().second)
        assertEquals(NightLook.UNLOCKED, seven[4].second)
        assertEquals(NightLook.NONE, seven[5].second)
    }
}
