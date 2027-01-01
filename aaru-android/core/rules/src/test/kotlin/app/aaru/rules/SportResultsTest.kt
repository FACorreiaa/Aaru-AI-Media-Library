package app.aaru.rules

import app.aaru.api.generated.models.SportBout
import app.aaru.api.generated.models.SportBroadcast
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SportResultsTest {
    @Test
    fun `a table keeps its order within each group`() {
        val groups = standingsGroups(
            listOf(
                standing(1, "Celtics", "Eastern Conference"),
                standing(1, "Thunder", "Western Conference"),
                standing(2, "Knicks", "Eastern Conference")
            )
        )
        assertEquals(listOf("Eastern Conference", "Western Conference"), groups.map { it.name })
        assertEquals(listOf("Celtics", "Knicks"), groups[0].rows.map { it.team.name })
    }

    @Test
    fun `a league without groups is one group without a name`() {
        val groups = standingsGroups(listOf(standing(1, "Arsenal"), standing(2, "Manchester City", " ")))
        assertNull(groups.single().name)
        assertEquals(2, groups.single().rows.size)
    }

    @Test
    fun `a note is said once for the places that share it`() {
        val rows = listOf("Champions League", "Champions League", null, "Relegation", "")
            .mapIndexed { at, note -> standing(at + 1, "Team $at", note = note) }
        assertEquals(listOf("Champions League", null, null, "Relegation", null), rows.indices.map(rows::noteAt))
    }

    @Test
    fun `form is the last five results`() {
        assertEquals("WDLWW", standing(1, "Arsenal").copy(form = "LLWDLWW").lastFive)
        assertEquals("WD", standing(1, "Arsenal").copy(form = "WD").lastFive)
        assertNull(standing(1, "Arsenal").copy(form = "").lastFive)
    }

    @Test
    fun `a card's fights stand under its parts`() {
        fun bout(winner: String, part: String?) = SportBout(winner, "Loser", SportBout.Outcome.win, segment = part)
        val parts =
            cardParts(listOf(bout("Lopes", "Main card"), bout("Hooper", "Preliminary card"), bout("Yannis", null)))
        assertEquals(listOf("Main card", "Preliminary card", null), parts.map { it.name })
        assertEquals("Lopes", parts[0].bouts.single().winner)
    }

    @Test
    fun `channels stand under their countries by name, and those without one come last`() {
        val channels = listOf(
            "Sky" to "United Kingdom",
            "Somewhere" to null,
            "Canal+" to "France",
            "TNT" to "United Kingdom"
        )
            .map { (channel, country) -> SportBroadcast(channel, country) }
        val countries = channelsByCountry(channels, Locale.UK)
        assertEquals(listOf("France", "United Kingdom", null), countries.map { it.country })
        assertEquals(listOf("Sky", "TNT"), countries[1].channels.map { it.channel })
    }

    @Test
    fun `countries are called and ordered as the reader has them, and the device's own is offered`() {
        val all = WatchCountry.all(Locale.GERMANY)
        assertEquals("Deutschland", all.first { it.code == "DE" }.name)
        assertTrue("Ä stands with A", all.indexOfFirst { it.code == "EG" } < all.indexOfFirst { it.code == "BE" })
        assertEquals(WatchCountry("PT", "Portugal"), WatchCountry.suggested(Locale.forLanguageTag("pt-PT")))
        assertNull(WatchCountry.suggested(Locale.ENGLISH))
        assertNull("a region that is no country", WatchCountry.suggested(Locale.forLanguageTag("es-419")))
    }
}
