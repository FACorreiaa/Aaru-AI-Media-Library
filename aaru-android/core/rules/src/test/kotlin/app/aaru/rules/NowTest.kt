package app.aaru.rules

import app.aaru.api.generated.models.BookProgress
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryRunSummary
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MangaProgress
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.ShowProgress
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NowTest {
    private val run = UUID.fromString("0193d1a4-7d2c-7c3e-9a55-1f6f0a2b3c4d")

    private fun LibraryEntry.item() = NowItem(this, checkNotNull(title.kind))

    private fun List<NowItem>.names() = map { it.entry.title.title }

    @Test
    fun `a show ticks its next episode, and finishes only when there is none`() {
        val watching = entry("Severance") { copy(progress = ShowProgress(3, 9, EpisodeRef(1, 4))) }.item()
        assertEquals(Position.Episodes(3, 9), watching.position)
        assertEquals(1f / 3, watching.position?.done)
        assertEquals(listOf(NowStep.Tick(EpisodeRef(1, 4))), watching.steps)
        val caughtUp = entry("Silo") { copy(progress = ShowProgress(9, 9)) }.item()
        assertEquals(listOf(NowStep.Finish), caughtUp.steps)
        assertNull("nothing has aired", entry("Dune") { copy(progress = ShowProgress(0, 0)) }.item().position)
    }

    @Test
    fun `a book moves its page, by percent or by page`() {
        val half = entry("Dune", MediaType.book) { copy(bookProgress = percent("42.5")) }.item()
        assertEquals(Position.Percent(43), half.position)
        assertEquals(listOf(NowStep.Page, NowStep.Finish), half.steps)
        val paged = entry("Piranesi", MediaType.book) {
            copy(bookProgress = BookProgress(page = 120)).about { copy(pageCount = 240) }
        }.item()
        assertEquals(Position.Page(120, 240), paged.position)
        assertEquals(0.5f, paged.position?.done)
        assertEquals(120, paged.page)
        assertNull("no page count, no share", Position.Page(10, null).done)
        assertEquals("past the last page is all of it", 1f, Position.Page(300, 240).done)
    }

    @Test
    fun `a manga reads its next chapter`() {
        val berserk = entry("Berserk", MediaType.manga) { copy(mangaProgress = MangaProgress(112, 12)) }.item()
        assertEquals(Position.Chapters(112, null, 12), berserk.position)
        assertNull(berserk.position?.done)
        assertEquals(NowStep.Chapter(113), berserk.steps.first())
        assertEquals(NowStep.Chapter(1), entry("Monster", MediaType.manga).item().steps.first())
        assertEquals(0.25f, Position.Chapters(25, 100, null).done)
    }

    @Test
    fun `a rewatch is read from its run, never from the first watch`() {
        val again = entry("Dark", status = LibraryStatus.finished) {
            copy(
                progress = ShowProgress(8, 8),
                activeRun = LibraryRunSummary(run, epoch, progress = ShowProgress(1, 8, EpisodeRef(1, 2)))
            )
        }.item()
        assertEquals(run, again.run)
        assertEquals(Position.Episodes(1, 8), again.position)
        assertEquals(listOf(NowStep.Tick(EpisodeRef(1, 2))), again.steps)
        val reread = entry("Berserk", MediaType.manga, LibraryStatus.finished) {
            copy(mangaProgress = MangaProgress(364), activeRun = LibraryRunSummary(run, epoch))
        }.item()
        assertNull(reread.position)
        assertEquals(NowStep.Chapter(1), reread.steps.first())
    }

    @Test
    fun `now holds what is in progress or being rewatched, newest activity first`() {
        val entries = listOf(
            entry("Severance", changed = 1),
            entry("Ticked", changed = 0) { copy(lastWatchedAt = epoch.plusDays(9)) },
            entry("Dark", status = LibraryStatus.finished, changed = 3) {
                copy(activeRun = LibraryRunSummary(run, epoch))
            },
            entry("Paused", status = LibraryStatus.onHold, changed = 8),
            entry("Frieren", changed = 5) { copy(inBacklog = true).about { copy(isAnime = true) } },
            entry("Dune", MediaType.book),
            entry("Later", MediaType.unknown)
        )
        val (watching, reading) = nowTitles(entries)
        assertEquals(listOf("Ticked", "Dark", "Severance"), watching.active.names())
        assertEquals(listOf("Frieren"), watching.backlog.names())
        assertEquals(NowGroup.Reading, reading.group)
        assertEquals("a group with nothing is left out", 2, nowTitles(entries).size)
        assertEquals(listOf(NowGroup.Reading), nowTitles(entries, MediaKind.Book).map { it.group })
    }

    @Test
    fun `sorts by name or by what airs next, and those that do not air stay in order`() {
        val items = listOf("b", "A", "c").map { entry(it).item() }
        assertEquals(listOf("A", "b", "c"), items.sortedFor(NowSort.Title).names())
        val airings = mapOf(items[2].entry.id to epoch.plusDays(1))
        assertEquals(listOf("c", "b", "A"), items.sortedFor(NowSort.AirsNext, airings).names())
        assertEquals(items, items.sortedFor(NowSort.Recent))
    }

    @Test
    fun `mark watched is for a film or a show with something left`() {
        assertTrue(entry("Arrival", MediaType.movie, LibraryStatus.wishlist).canMarkWatched)
        assertTrue(entry("Severance") { copy(progress = ShowProgress(3, 9)) }.canMarkWatched)
        assertTrue("its episodes are not in yet", entry("Severance").canMarkWatched)
        assertFalse(entry("Severance") { copy(progress = ShowProgress(9, 9)) }.canMarkWatched)
        assertFalse(entry("Arrival", MediaType.movie, LibraryStatus.finished).canMarkWatched)
        assertFalse(entry("Dune", MediaType.book).canMarkWatched)
    }
}
