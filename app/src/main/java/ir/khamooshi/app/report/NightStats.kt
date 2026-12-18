package ir.khamooshi.app.report

import java.time.LocalDate

/** One night as stored in history. Times are wall-clock milliseconds. */
data class NightSummary(
    val night: LocalDate,
    val startWall: Long,
    val plannedEndWall: Long,
    val endWall: Long?,
    val stops: Int,
    val unlocks: Int,
) {
    val finished: Boolean get() = endWall != null
    val respected: Boolean get() = unlocks == 0
}

enum class NightLook { QUIET, UNLOCKED, NONE }

/** Pure numbers for the morning report and the streak. */
object NightStats {
    private const val UNLOCK_MINUTES = 10L

    /** Minutes the phone stayed quiet: the lock's length minus the unlocked minutes. */
    fun quietMinutes(n: NightSummary): Long {
        val end = n.endWall ?: n.plannedEndWall
        val total = ((end - n.startWall) / 60_000).coerceAtLeast(0)
        return (total - n.unlocks * UNLOCK_MINUTES).coerceAtLeast(0)
    }

    /**
     * Nights in a row without an unlock, newest first. Nights with no lock are skipped. A running
     * night counts only once it ends, but an unlock during it ends the streak at once.
     */
    fun streak(nights: List<NightSummary>): Int {
        var count = 0
        for (n in nights.sortedByDescending { it.night }) {
            if (!n.respected) break
            if (n.finished) count++
        }
        return count
    }

    /** The 7 nights ending at [lastNight], oldest first. */
    fun lastSeven(nights: List<NightSummary>, lastNight: LocalDate): List<Pair<LocalDate, NightLook>> {
        val byDate = nights.associateBy { it.night }
        return (6 downTo 0).map { back ->
            val d = lastNight.minusDays(back.toLong())
            val n = byDate[d]
            d to when {
                n == null -> NightLook.NONE
                n.respected -> NightLook.QUIET
                else -> NightLook.UNLOCKED
            }
        }
    }
}
