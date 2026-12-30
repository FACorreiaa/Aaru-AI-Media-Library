package app.aaru.rules

import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.ImportJob.Source
import app.aaru.api.generated.models.ImportJob.State
import app.aaru.api.generated.models.ImportStats
import java.time.OffsetDateTime
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureTest {
    private val at = OffsetDateTime.parse("2026-12-30T09:00:00Z")

    private fun job(state: State, stats: ImportStats = ImportStats(0, 0, 0, 0), source: Source = Source.capture) =
        ImportJob(UUID(0, 1), source, state, stats, at, at, rowsTotal = 0, rowsMatched = 0)

    @Test
    fun `a link alone is a link, and anything else is text`() {
        assertEquals(Capture.Link("https://anilist.co/manga/30002"), captureOf(" https://anilist.co/manga/30002\n"))
        assertEquals(Capture.Link("HTTP://example.com"), captureOf("HTTP://example.com"))
        listOf("Dune", "see https://anilist.co/manga/30002", "ftp://example.com/a", "https://", "https:dune")
            .forEach { assertEquals(Capture.Text(it), captureOf(it)) }
        assertNull(captureOf(" \n "))
    }

    @Test
    fun `text and pictures go to the model, a link never does`() {
        assertTrue(Capture.Text("Dune").goesToModel)
        assertTrue(Capture.Pictures(listOf(ByteArray(1))).goesToModel)
        assertFalse(Capture.Link("https://anilist.co/manga/30002").goesToModel)
    }

    @Test
    fun `a picture stays whole up to 12 by 5, and a taller one is cut with a tenth shared`() {
        assertEquals(listOf(PictureSlice(0, 2_400)), pictureSlices(1_000, 2_400))
        assertEquals(listOf(PictureSlice(0, 600)), pictureSlices(4_000, 600))
        assertEquals(
            listOf(PictureSlice(0, 2_200), PictureSlice(1_980, 2_200), PictureSlice(3_960, 1_040)),
            pictureSlices(1_000, 5_000)
        )
        assertEquals("a last piece that adds nothing is not cut", 1_980 + 2_200, pictureSlices(1_000, 4_180).last().end)
        assertEquals(2, pictureSlices(1_000, 4_180).size)
    }

    @Test
    fun `a capture waits while it is read and until it is approved`() {
        listOf(State.queued, State.running, State.planned).forEach { assertTrue(job(it).isWaitingCapture) }
        listOf(State.succeeded, State.partial, State.failed).forEach { assertFalse(job(it).isWaitingCapture) }
        assertFalse(job(State.planned, source = Source.trakt).isWaitingCapture)
    }

    @Test
    fun `its plan says what it adds and what needs a pick`() {
        fun plan(created: Int = 0, updated: Int = 0, skipped: Int = 0, unmatched: Int = 0) =
            job(State.planned, ImportStats(created, updated, skipped, unmatched)).captured
        assertEquals(Captured.Found(adds = 7, picks = 2), plan(created = 5, updated = 2, skipped = 3, unmatched = 2))
        assertEquals(Captured.Found(adds = 0, picks = 1), plan(unmatched = 1))
        assertEquals(Captured.AllThere, plan(skipped = 4))
        assertEquals(Captured.NothingChosen, plan())
        assertNull("still being read", job(State.running).captured)
    }
}
