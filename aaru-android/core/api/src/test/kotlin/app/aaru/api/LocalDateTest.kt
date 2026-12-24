package app.aaru.api

import app.aaru.api.generated.models.Tonight
import java.time.LocalDate
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** A day with no time, as Tonight, streaks and the leaderboard send it. */
class LocalDateTest {
    @Test
    fun `reads a day and writes it back`() {
        val sent = """{"day":"2026-12-24","picks":[]}"""
        val tonight = AaruJson.decodeFromString<Tonight>(sent)
        assertEquals(LocalDate.of(2026, 12, 24), tonight.day)
        assertEquals(sent, AaruJson.encodeToString(tonight))
    }

    @Test
    fun `anything else is an answer that cannot be read`() {
        assertThrows(SerializationException::class.java) {
            AaruJson.decodeFromString<Tonight>("""{"day":"tonight","picks":[]}""")
        }
    }
}
