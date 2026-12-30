package app.aaru.feature.firstrun

import app.aaru.api.generated.models.ImportJob.Source
import app.aaru.api.generated.models.ImportJob.State
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.feature.firstrun.StartedImport.Stands
import java.time.OffsetDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The cases of `OnboardingFlowTests` about the history path. */
class BroughtTest {
    @Test
    fun `one that is matching goes before a plan that waits, and that before one that landed`() {
        assertEquals(ImportProgress.None, importProgress(listOf(job(State.failed))))
        assertEquals(ImportProgress.Landed, importProgress(listOf(job(State.failed), job(State.partial))))
        assertEquals(ImportProgress.Waiting, importProgress(listOf(job(State.succeeded), job(State.planned))))
        assertEquals(ImportProgress.Matching, importProgress(listOf(job(State.planned), job(State.queued))))
    }

    @Test
    fun `captures and listening histories fill no library`() {
        val others = listOf(job(State.planned, Source.capture), job(State.running, Source.lastfm))
        assertEquals(ImportProgress.None, importProgress(others))
        assertNull(startedImport(others))
    }

    @Test
    fun `the way back leads to what waits for the user, then to what matches, then to what landed`() {
        val landed = job(State.succeeded, days = 5)
        val matching = job(State.running, days = 4)
        val older = job(State.planned, days = 1)
        val newer = job(State.planned, days = 2)
        assertEquals(StartedImport(newer, Stands.Waiting), startedImport(listOf(landed, matching, older, newer)))
        assertEquals(StartedImport(matching, Stands.Matching), startedImport(listOf(landed, matching)))
        assertEquals(StartedImport(landed, Stands.Landed), startedImport(listOf(landed, job(State.failed, days = 9))))
    }

    @Test
    fun `favorites come rated first, then as they were last finished, then by name`() {
        fun finished(day: Int) = OffsetDateTime.parse("2026-12-0${day}T00:00:00Z")
        val library = listOf(
            entry(hit("Zodiac")),
            entry(hit("Alien")),
            entry(hit("Older")).copy(finishedAt = finished(1)),
            entry(hit("Newer")).copy(finishedAt = finished(2)),
            entry(hit("Good"), rating = "8"),
            entry(hit("Best"), rating = "9.5"),
            entry(hit("Planned"), LibraryStatus.wishlist, rating = "10")
        )
        assertEquals(
            listOf("Best", "Good", "Newer", "Older", "Alien", "Zodiac"),
            brought(library).favorites.map { it.hit.title }
        )
    }

    @Test
    fun `a kind brings thirty to star`() {
        assertEquals(30, brought(List(31) { entry(hit("Film $it")) } + entry(arrival)).favorites.size)
    }
}
