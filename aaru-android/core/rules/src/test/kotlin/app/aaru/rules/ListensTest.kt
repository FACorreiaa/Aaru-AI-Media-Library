package app.aaru.rules

import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.Listen
import app.aaru.api.generated.models.ListenTopItemsInner
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.MediaType
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ListensTest {
    private fun listen(id: String, at: String) = Listen(id, OffsetDateTime.parse(at), "Radiohead", "Nude")

    @Test
    fun `a listen is on the day it was where the user is, and the newest stays first`() {
        val late = listen("a", "2026-12-30T16:30:00Z")
        val early = listen("b", "2026-12-30T15:30:00Z")
        val before = listen("c", "2026-12-30T14:30:00Z")
        val listens = listOf(late, early, before)
        assertEquals(
            listOf(
                ListenDay(LocalDate.of(2026, 12, 31), listOf(late, early)),
                ListenDay(LocalDate.of(2026, 12, 30), listOf(before))
            ),
            listenDays(listens, ZoneId.of("Asia/Tokyo"))
        )
        assertEquals(LocalDate.of(2026, 12, 30), listenDays(listens, ZoneId.of("UTC")).single().day)
    }

    @Test
    fun `where it played stands in for an album that is not known`() {
        val listen = listen("a", "2026-12-30T16:30:00Z")
        assertNull(listen.source)
        assertNull(listen.copy(musicService = " ").source)
        assertEquals("youtube.com", listen.copy(musicService = "youtube.com").source)
        assertEquals("In Rainbows", listen.copy(album = "In Rainbows", musicService = "youtube.com").source)
    }

    @Test
    fun `a row is called by what is ranked, and says whose it is unless that is the name`() {
        val row = ListenTopItemsInner("Radiohead", 3, 12, track = "Nude", album = "In Rainbows")
        assertEquals("Radiohead" to null, row.name(ListenRank.Artists) to row.by(ListenRank.Artists))
        assertEquals("Nude" to "Radiohead", row.name(ListenRank.Tracks) to row.by(ListenRank.Tracks))
        assertEquals("In Rainbows" to "Radiohead", row.name(ListenRank.Albums) to row.by(ListenRank.Albums))
    }

    @Test
    fun `an album played is found in the library by its id, never by its name`() {
        val ids = ExternalIds(musicbrainz = "6e33")
        val album = entry("In Rainbows", MediaType.album) { copy(title = title.copy(ids = ids)) }
        val library = LibraryIndex(listOf(album))
        assertEquals(album.id, library.find(MediaRef(MediaType.album, ids = ids)))
        assertNull(library.find(MediaRef(MediaType.book, ids = ids)))
        assertNull(library.find(MediaRef(MediaType.album, title = "In Rainbows")))
    }
}
