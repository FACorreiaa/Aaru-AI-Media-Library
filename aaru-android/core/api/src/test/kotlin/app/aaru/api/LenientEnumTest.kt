package app.aaru.api

import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.ReactionSet
import app.aaru.api.generated.models.RealtimeEvent
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** What an installed app does with a value the server added after it was built. */
class LenientEnumTest {
    @Test
    fun `an unknown value is read as unknown, and the rest of the reply survives`() {
        assertEquals(
            listOf(MediaType.movie, MediaType.unknown, MediaType.book),
            AaruJson.decodeFromString<List<MediaType>>("""["movie","comic","book"]""")
        )
        val event = AaruJson.decodeFromString<RealtimeEvent>("""{"type":"room.opened","emoji":"🔥"}""")
        assertEquals(RealtimeEvent.Type.unknown, event.type)
        assertEquals("🔥", event.emoji)
    }

    @Test
    fun `a known value reads and writes as before`() {
        val json = """{"type":"message.created"}"""
        val event = AaruJson.decodeFromString<RealtimeEvent>(json)
        assertEquals(RealtimeEvent.Type.messagePeriodCreated, event.type)
        assertEquals(json, AaruJson.encodeToString(event))
        assertEquals("\"❤️\"", AaruJson.encodeToString(ReactionSet.Emoji.heart))
    }

    @Test
    fun `unknown is never sent`() {
        assertThrows(SerializationException::class.java) { AaruJson.encodeToString(MediaType.unknown) }
    }

    @Test
    fun `a status is one of the five`() {
        assertEquals(5, LibraryStatus.entries.size)
        assertThrows(SerializationException::class.java) {
            AaruJson.decodeFromString<LibraryStatus>("\"paused\"")
        }
    }
}
