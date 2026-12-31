package app.aaru.rules

import app.aaru.api.generated.models.Concert
import app.aaru.api.generated.models.ConcertPlace
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConcertsTest {
    private val concert = Concert("E1", "Radiohead", emptyList(), "2026-11-02", "https://www.ticketmaster.pt/event/E1")

    private fun place(name: String, region: String?, country: String?) =
        ConcertPlace(name, BigDecimal("38.72"), BigDecimal("-9.14"), region, country)

    @Test
    fun `a point is only ever known to about a kilometre`() {
        val point = ConcertPoint.of(38.72345, -9.13987)
        assertEquals("38.72" to "-9.14", point.run { "$latitude" to "$longitude" })
        assertEquals("a step across the street is the same point", point, ConcertPoint.of(38.7241, -9.1379))
    }

    @Test
    fun `a city is told apart by what is around it, each once`() {
        assertEquals("Lisbon, Portugal", place("Lisboa", "Lisbon", "Portugal").detail)
        assertEquals("Portugal", place("Lisbon", "Lisbon", "Portugal").detail)
        assertNull(place("Monaco", "", "Monaco").detail)
        assertNull(place("Atlantis", null, null).detail)
    }

    @Test
    fun `the day and time are the venue's, and one that cannot be read is left out`() {
        val known = concert.copy(localTime = "21:00")
        assertEquals(LocalDate.of(2026, 11, 2) to LocalTime.of(21, 0), known.day to known.time)
        assertNull(concert.time)
        val odd = concert.copy(localDate = "soon", localTime = "late")
        assertNull(odd.day)
        assertNull(odd.time)
    }

    @Test
    fun `only a web page is opened for tickets`() {
        assertEquals(concert.url, concert.tickets)
        assertNull(concert.copy(url = "intent://pay#Intent;end").tickets)
        assertNull(concert.copy(url = "").tickets)
    }

    @Test
    fun `a name is searched for from two letters, trimmed, and not without end`() {
        assertEquals("U2", searchable("  U2 "))
        assertNull(searchable(" a "))
        assertEquals(100, searchable("a".repeat(400))?.length)
    }

    @Test
    fun `anywhere is for an artist only`() {
        assertTrue(ConcertSearch(artist = ConcertArtist("Lorde"), anywhere = true).isAnywhere)
        assertFalse("without one it is what was last chosen", ConcertSearch(anywhere = true).isAnywhere)
    }
}
