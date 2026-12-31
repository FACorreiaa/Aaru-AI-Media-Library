package app.aaru.api

import app.aaru.api.generated.models.ConcertSearchRequest
import app.aaru.api.generated.models.ConcertSearchScope
import app.aaru.api.generated.models.ConcertsNearRequest
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** A choice of numbers is a number on the wire, as the server reads it. */
class NumberEnumTest {
    @Test
    fun `writes and reads a number, not text`() {
        val near = ConcertsNearRequest(ConcertsNearRequest.RadiusKm._50, page = 2)
        assertEquals("""{"radiusKm":50,"page":2}""", AaruJson.encodeToString(near))
        assertEquals(near, AaruJson.decodeFromString<ConcertsNearRequest>("""{"radiusKm":50,"page":2}"""))
        val search =
            ConcertSearchRequest("Lorde", ConcertSearchScope.anywhere, ConcertSearchRequest.RadiusKm._100, page = 2)
        assertEquals("""{"q":"Lorde","scope":"anywhere","radiusKm":100,"page":2}""", AaruJson.encodeToString(search))
    }

    @Test
    fun `a number that is none of them cannot be read`() {
        assertThrows(SerializationException::class.java) {
            AaruJson.decodeFromString<ConcertsNearRequest>("""{"radiusKm":60}""")
        }
    }
}
