package az.adiak.teammaker.mobile

import az.adiak.teammaker.mobile.data.PointEvent
import az.adiak.teammaker.mobile.data.Profile
import az.adiak.teammaker.mobile.data.Snapshot
import az.adiak.teammaker.mobile.data.gainSince
import az.adiak.teammaker.mobile.data.rankOf
import az.adiak.teammaker.mobile.data.runningTotal
import az.adiak.teammaker.mobile.data.weekBars
import az.adiak.teammaker.mobile.i18n.I18n
import java.time.Instant
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsTest {

    private val me = Profile(id = "u1", name = "Test User", points = 30)

    private fun snapshot(vararg events: PointEvent) =
        Snapshot(me = me, access = null, pointEvents = events.toList())

    private fun event(id: Long, amount: Int, daysAgo: Long) = PointEvent(
        id = id,
        userId = "u1",
        amount = amount,
        kind = "manual",
        createdAt = Instant.now().minus(daysAgo, ChronoUnit.DAYS).toString(),
    )

    @Test
    fun `rank ladder follows the web thresholds`() {
        assertEquals(I18n.t("Newcomer"), rankOf(0).name)
        assertEquals(0, rankOf(0).pct)
        assertEquals(I18n.t("Speaker"), rankOf(10).name)
        assertEquals(I18n.t("Orator"), rankOf(25).name)
        assertEquals(I18n.t("Maestro"), rankOf(50).name)
        assertEquals(100, rankOf(80).pct)
        assertEquals(50, rankOf(5).pct)
    }

    @Test
    fun `weekly gain only counts the last seven days`() {
        val snap = snapshot(event(1, 5, 1), event(2, 7, 20))
        assertEquals(5, snap.gainSince())
    }

    @Test
    fun `weekly gain ignores other students`() {
        val foreign = event(1, 40, 1).copy(userId = "u2")
        assertEquals(0, snapshot(foreign).gainSince())
    }

    @Test
    fun `week bars always describe seven days`() {
        val bars = snapshot(event(1, 3, 0)).weekBars()
        assertEquals(7, bars.size)
        assertEquals(3, bars.last().value)
        assertTrue(bars.dropLast(1).all { it.value == 0 })
    }

    @Test
    fun `running total ends on the current score`() {
        val snap = snapshot(event(1, 10, 2), event(2, 20, 1))
        val series = snap.runningTotal()
        assertEquals(2, series.size)
        assertEquals(30, series.last().total)
        assertEquals(10, series.first().total)
    }

    @Test
    fun `running total is empty without events`() {
        assertTrue(snapshot().runningTotal().isEmpty())
    }
}
