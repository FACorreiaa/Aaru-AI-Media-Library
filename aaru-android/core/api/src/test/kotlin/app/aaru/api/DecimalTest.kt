package app.aaru.api

import app.aaru.api.generated.models.BookProgress
import app.aaru.api.generated.models.LibraryItemPatch
import java.math.BigDecimal
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Ratings and percents are decimals in the client and plain numbers on the wire. */
class DecimalTest {
    @Test
    fun `reads a whole number and a half`() {
        assertEquals(BigDecimal("42.5"), AaruJson.decodeFromString<BookProgress>("""{"percent":42.5}""").percent)
        assertEquals(BigDecimal("8"), AaruJson.decodeFromString<BookProgress>("""{"percent":8}""").percent)
    }

    @Test
    fun `writes a number, not text, and leaves out what is not set`() {
        assertEquals("""{"rating":8.5}""", AaruJson.encodeToString(LibraryItemPatch(rating = BigDecimal("8.5"))))
        assertEquals("""{"rating":100}""", AaruJson.encodeToString(LibraryItemPatch(rating = BigDecimal("1E+2"))))
    }

    @Test
    fun `anything else is an answer that cannot be read`() {
        listOf("\"8.5\"", "true", "[8]").forEach { wrong ->
            assertThrows(SerializationException::class.java) {
                AaruJson.decodeFromString<BookProgress>("""{"percent":$wrong}""")
            }
        }
    }
}
