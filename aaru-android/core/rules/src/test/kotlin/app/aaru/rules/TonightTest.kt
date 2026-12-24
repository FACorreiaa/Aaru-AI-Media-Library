package app.aaru.rules

import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.Tonight
import app.aaru.api.generated.models.TonightPick
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TonightTest {
    private val tonight = "2026-10-21T20:00:00Z"

    private fun TonightPicks?.items() = listOfNotNull(this?.first?.item, this?.also?.item)

    @Test
    fun `made on the device, it leads with Continue watching, then what airs today`() {
        val today = listOf(airing(4, tonight), airing(3, tonight))
        val picks = TonightPicks.composed(listOf(continuing(1), continuing(2)), today)
        assertEquals(TonightPicks(Pick.Continuing(continuing(1)), Pick.Airing(airing(4, tonight))), picks)
        assertNull(TonightPicks.composed(emptyList(), emptyList()))
        assertEquals(
            "the second show when nothing airs",
            listOf(item(1), item(2)),
            TonightPicks.composed(listOf(continuing(1), continuing(2)), emptyList()).items()
        )
        assertEquals("an airing alone", listOf(item(4)), TonightPicks.composed(emptyList(), today.take(1)).items())
    }

    @Test
    fun `never one show twice, nor what was set aside`() {
        val twice = TonightPicks.composed(listOf(continuing(1)), listOf(airing(1, tonight)))
        assertNull(twice?.also)
        val cards = listOf(continuing(1), continuing(2))
        assertEquals(listOf(item(2)), TonightPicks.composed(cards, emptyList(), setOf(item(1))).items())
        val picks = listOf(ranked(1), ranked(2))
        assertEquals(listOf(item(2)), TonightPicks.ranked(picks, emptyList(), setOf(item(1))).items())
        assertNull(TonightPicks.ranked(picks.take(1), emptyList(), setOf(item(1))))
    }

    @Test
    fun `the server's order holds, and a show gets its card to be marked from`() {
        val picks = listOf(ranked(2), ranked(1, TonightPick.Kind.start))
        val made = TonightPicks.ranked(picks, listOf(continuing(1), continuing(2)))
        assertEquals(continuing(2), made?.first?.next)
        assertNull("a film is never marked from Tonight", made?.also?.next)
    }

    @Test
    fun `the episode is the card's once that moves on`() {
        val moved = continuing(1).ticked()
        val pick = TonightPicks.ranked(listOf(ranked(1)), listOfNotNull(moved))?.first
        assertEquals(EpisodeRef(4, 4), pick?.episode)
        assertNull("the old name does not stay", pick?.episodeName)
        val alone = TonightPicks.ranked(listOf(ranked(1)), emptyList())?.first
        assertEquals(EpisodeRef(4, 3) to "Hello", alone?.episode to alone?.episodeName)
        val airs = Pick.Airing(airing(2, tonight))
        assertEquals(EpisodeRef(2, 5) to null, airs.episode to airs.episodeName)
        assertEquals(show(2), airs.title)
    }

    @Test
    fun `a season is marked only while more of it has aired`() {
        assertEquals(continuing(1), Pick.Continuing(continuing(1)).season)
        assertNull(Pick.Continuing(continuing(1).copy(isFinale = true)).season)
        assertNull(Pick.Continuing(continuing(1).copy(remainingCount = 1)).season)
        assertNull(Pick.Airing(airing(1, tonight)).season)
        assertNull(Pick.Ranked(ranked(1), null).season)
    }

    @Test
    fun `an answer is for its own day`() {
        val answer = Tonight(LocalDate.of(2026, 10, 21), emptyList())
        assertTrue(answer.isFor(LocalDate.of(2026, 10, 21)))
        assertFalse(answer.isFor(LocalDate.of(2026, 10, 22)))
    }
}
