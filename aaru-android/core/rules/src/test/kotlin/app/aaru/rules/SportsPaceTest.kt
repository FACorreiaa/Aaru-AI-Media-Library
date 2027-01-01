package app.aaru.rules

import app.aaru.api.generated.models.SportEntity
import app.aaru.api.generated.models.SportEntityKind
import app.aaru.api.generated.models.SportEntityPage
import app.aaru.api.generated.models.SportEventStatus
import app.aaru.api.generated.models.SportFavorite
import app.aaru.api.generated.models.SportFavorites
import app.aaru.api.generated.models.SportSchedule
import app.aaru.api.generated.models.SportScheduleGroup
import app.aaru.api.generated.models.SportStandings
import app.aaru.api.generated.models.SportStandingsList
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SportsPaceTest {
    private val now = Instant.parse("2026-12-19T15:30:00Z")
    private val still = SportsSeen(pending = false, live = false)
    private val pending = SportsSeen(pending = true, live = false)
    private val live = SportsSeen(pending = false, live = true)
    private val arsenal = SportEntity(SportEntityKind.team, "133604", "Arsenal", "Soccer", following = true)

    @Test
    fun `what is pending is asked for again in seconds a few times, and then less often`() {
        val pace = SportsPace()
        repeat(SportsPace.QUICK_TRIES) { assertEquals(SportsPace.QUICK, pace.next(pending)) }
        assertEquals(SportsPace.SLOW, pace.next(pending))
        assertNull(pace.next(still))
        assertEquals("what is pending later is a new wait", SportsPace.QUICK, pace.next(pending))
    }

    @Test
    fun `a live match is asked for every minute and a half, also after an answer that did not come`() {
        val pace = SportsPace()
        assertEquals(SportsPace.SLOW, pace.next(live))
        assertEquals(SportsPace.SLOW, pace.next(null))
        assertNull(pace.next(still))
        assertNull(pace.next(null))
        assertNull("nothing ever came", SportsPace().next(null))
    }

    @Test
    fun `two answers on one screen are asked for again while either needs it`() {
        assertEquals(SportsSeen(pending = true, live = true), pending + live)
        assertEquals(still, still + still)
    }

    @Test
    fun `a day, the follows and a page are live with a match that is, or that should have begun`() {
        fun day(vararg status: SportEventStatus) = SportSchedule(
            "2026-12-19",
            listOf(SportScheduleGroup("Premier League", "Soccer", status.map { match(it) })),
            pending = false,
            unavailable = false
        )
        assertEquals(live, day(SportEventStatus.finished, SportEventStatus.live).seen(now))
        assertEquals("it began half an hour ago", live, day(SportEventStatus.scheduled).seen(now))
        assertEquals(still, day(SportEventStatus.scheduled).seen(now.minusSeconds(3600)))

        fun follows(favorite: SportFavorite) = SportFavorites(listOf(favorite), unavailable = false).seen(now)
        assertEquals(live, follows(SportFavorite(arsenal, listOf(match(SportEventStatus.live)), pending = false)))
        assertEquals(live, follows(SportFavorite(arsenal, emptyList(), pending = false, next = match())))
        assertEquals(pending, follows(SportFavorite(arsenal, emptyList(), pending = true)))

        val page = SportEntityPage(arsenal, emptyList(), emptyList(), emptyList(), pending = true, unavailable = false)
        assertEquals(pending, page.seen(now))
        assertEquals(pending + live, page.copy(next = listOf(match())).seen(now))
    }

    @Test
    fun `tables are asked for again only while one is pending`() {
        val table = SportStandings("4328", emptyList(), pending = false, unavailable = false)
        assertEquals(still, SportStandingsList(listOf(table), pending = false, unavailable = false).seen())
        val one = listOf(table, table.copy(pending = true))
        assertEquals(pending, SportStandingsList(one, pending = false, unavailable = false).seen())
        assertEquals(pending, one.last().seen())
    }
}
