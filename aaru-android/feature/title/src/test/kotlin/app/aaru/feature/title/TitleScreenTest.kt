package app.aaru.feature.title

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryItemPatch
import app.aaru.api.generated.models.LibraryItemPatch.Clear
import app.aaru.api.generated.models.LibraryRunPatch
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.data.title.TitleWrite
import app.aaru.data.title.Written
import app.aaru.design.AaruTheme
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class TitleScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var content by mutableStateOf<TitleContent>(TitleContent.Loading)
    private val told = mutableListOf<Any?>()
    private val on = TitleCallbacks(
        ways = WaysOn(onOpenPage = { told += it }, onWorld = { told += "world" }),
        item = ItemCallbacks(
            onStatus = { told += it },
            onRate = { told += it },
            onNote = { told += it },
            onChange = { told += it },
            onList = { told += "list" },
            onRemove = { told += "removed" }
        ),
        episodes = EpisodeCallbacks({ told += it }, { told += it }, { told += "show" }),
        again = AgainCallbacks({ told += it }, { told += it })
    )

    private fun show(room: TitleContent) {
        content = room
        compose.setContent { AaruTheme { TitleScreen(content, SnackbarHostState(), on) } }
    }

    private fun scrollTo(matcher: SemanticsMatcher) =
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(matcher)

    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
    }

    private fun cell(text: String) = compose.onNodeWithContentDescription(text)

    @Test
    fun `a cell ticks, a long press shows the episode, and one not out yet only shows itself`() {
        show(room(severance, severanceTitle))
        val out = "Season 1, Episode 4, Part 4"
        scrollTo(hasContentDescription(out))
        cell(out).performClick()
        assertEquals(listOf<Any?>(EpisodeRef(1, 4)), told)
        cell(out).performTouchInput { longClick() }
        compose.onNodeWithText("Aired Mar 11, 2022 · 48 min").assertExists()
        compose.onNodeWithContentDescription("Next episode").performClick()
        compose.onNodeWithText("Aired Mar 18, 2022 · 48 min").assertExists()
        assertEquals("looking ticks nothing", 1, told.size)
    }

    @Test
    fun `an episode that has not aired cannot be ticked`() {
        show(room(severance, severanceTitle))
        val coming = "Season 2, Episode 3, Part 3"
        scrollTo(hasContentDescription(coming))
        cell(coming).performClick()
        compose.onNodeWithText("Airs Dec 31, 2026 · 48 min").assertExists()
        compose.onNode(hasText("Watched") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))
            .assertIsNotEnabled()
        assertTrue(told.isEmpty())
    }

    @Test
    fun `the season being watched is open, and stays open once it is done`() {
        val done = severance.copy(progress = severance.progress?.copy(nextEpisode = EpisodeRef(2, 1)))
        show(room(severance, severanceTitle))
        scrollTo(hasText("9. Part 9"))
        content = room(done, severanceTitle)
        compose.waitForIdle()
        compose.onNodeWithText("9. Part 9").assertExists()
        scrollTo(hasContentDescription("Mark watched: Season 2"))
        compose.onNodeWithContentDescription("Mark watched: Season 2").performClick()
        assertEquals(listOf<Any?>(2), told)
        compose.onNodeWithContentDescription("Show the episodes of Season 2").assertExists()
    }

    @Test
    fun `the next step, the status and the whole show`() {
        show(room(severance, severanceTitle))
        tap("Mark S1 · E4 watched")
        compose.onNodeWithContentDescription("Status: Watching").performClick()
        tap("On hold")
        compose.onNodeWithContentDescription("More").performClick()
        tap("Mark show watched")
        assertEquals(listOf<Any?>(EpisodeRef(1, 4), LibraryStatus.onHold, "show"), told)
    }

    @Test
    fun `a title goes on a list, and removing it asks first`() {
        show(room(arrival))
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Mark show watched").assertDoesNotExist()
        tap("Add to a list…")
        assertEquals(listOf<Any?>("list"), told)
        told.clear()
        compose.onNodeWithContentDescription("More").performClick()
        tap("Remove from library…")
        assertTrue(told.isEmpty())
        tap("Remove")
        assertEquals(listOf<Any?>("removed"), told)
    }

    @Test
    fun `the slider steps by half points, and not rated rests at 5 without saying so`() {
        show(room(arrival))
        val slider = compose.onNodeWithContentDescription("Rating")
        compose.onNodeWithText("Clear").assertDoesNotExist()
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(8.4f) }
        assertEquals(listOf<Any?>(BigDecimal("8.5")), told)
        content = room(arrival.copy(rating = BigDecimal("8.5")))
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        assertEquals(BigDecimal(0), told.last())
        compose.onNodeWithContentDescription("Clear rating").performClick()
        assertNull(told.last())
        assertEquals("5", ratingWords(5f.toHalves(), Locale.US))
        assertEquals("9,5", ratingWords(9.5f.toHalves(), Locale.GERMANY))
    }

    @Test
    fun `a page is saved once it is another, and a change elsewhere keeps what is being typed`() {
        show(room(dune))
        val field = compose.onNode(hasSetTextAction() and hasContentDescription("Page"))
        compose.onNodeWithText("of 412").assertExists()
        compose.onNodeWithText("Save").assertDoesNotExist()
        field.performTextReplacement("150x")
        field.performTextReplacement("150")
        content = room(dune.copy(isOwned = true, bookProgress = dune.bookProgress?.copy(page = 130)))
        compose.waitForIdle()
        field.assertTextContains("150")
        field.performImeAction()
        assertEquals(listOf<Any?>(LibraryItemPatch(bookPage = 150)), told)
        content = room(dune.copy(bookProgress = dune.bookProgress?.copy(page = 150)))
        compose.onNodeWithText("Save").assertDoesNotExist()
        content = room(dune.copy(bookProgress = dune.bookProgress?.copy(page = 160)))
        compose.waitForIdle()
        field.assertTextContains("160")
    }

    @Test
    fun `a note keeps its words until they are saved`() {
        show(room(severance, severanceTitle))
        val field = hasSetTextAction() and hasContentDescription("Notes")
        scrollTo(field)
        compose.onNodeWithText("Save note").assertDoesNotExist()
        compose.onNode(field).performTextReplacement("Better the second time.")
        scrollTo(hasText("Save note"))
        tap("Save note")
        assertEquals(listOf<Any?>("Better the second time."), told)
    }

    @Test
    fun `a rewatch is counted, ticked to its end, or stopped`() {
        show(room(dark, darkTitle))
        compose.onNodeWithText("Mark S1 · E2 rewatched").assertExists()
        scrollTo(hasText("Watch again"))
        compose.onNodeWithText("Watched 2×").assertExists()
        compose.onNodeWithText("1 of 6 episodes", substring = true).assertExists()
        val run = checkNotNull(dark.activeRun).id
        scrollTo(hasText("Stop rewatching"))
        tap("Mark all rewatched")
        tap("Stop rewatching")
        tap("Show first watch")
        scrollTo(hasContentDescription("Remove: Rewatch 1"))
        compose.onNodeWithContentDescription("Remove: Rewatch 1").performClick()
        val expected = listOf(TitleWrite.Show(run), TitleWrite.DeleteRun(run), true, TitleWrite.DeleteRun(UUID(0, 2)))
        assertEquals(expected, told)
    }

    @Test
    fun `a film is only logged again, and a book is read again`() {
        show(room(arrival))
        scrollTo(hasText("Log a rewatch"))
        compose.onNodeWithText("Start rewatch").assertDoesNotExist()
        content = room(dune.copy(status = LibraryStatus.finished, canRevisit = true))
        scrollTo(hasText("Start reread"))
        tap("Start reread")
        assertEquals(listOf<Any?>(TitleWrite.StartRun(log = false)), told)
    }

    @Test
    fun `where to watch opens the browser, and an album lists its discs`() {
        show(room(severance, severanceTitle).copy(places = places))
        scrollTo(hasText("Streaming data from JustWatch"))
        compose.onNodeWithText("Rent").assertDoesNotExist()
        compose.onNodeWithContentDescription("All options, on TMDB in your browser").performClick()
        assertEquals(listOf<Any?>(places.link), told)
        content = room(album, albumTitle)
        scrollTo(hasText("3 tracks, 9 minutes"))
        compose.onNodeWithText("Disc 2").assertExists()
    }

    @Test
    fun `episodes that did not load say so, and never read as none`() {
        show(room(severance, null))
        compose.waitForIdle()
        content = room(severance, null).copy(failed = CallResult.Offline, behind = CallResult.Offline)
        compose.onNodeWithText("Offline. Showing what this device has.").assertIsDisplayed()
        scrollTo(hasText("Episodes didn’t load") or hasText("Episodes didn't load"))
        content = TitleContent.Missing(CallResult.Refused(null))
        compose.onNodeWithText("This title didn't load").assertExists()
    }

    @Test
    fun `each write is said in a few words`() {
        val words = RuntimeEnvironment.getApplication().resources
        val undo = UUID(0, 9)

        fun said(write: TitleWrite, entry: LibraryEntry = severance, episodes: Int = 0) =
            Told.Wrote(write, Written(entry, undo, episodes)).toast(words)?.message

        fun item(patch: LibraryItemPatch) = said(TitleWrite.Item(patch))
        val run = UUID(0, 1)
        val fourth = EpisodeRef(1, 4)
        assertEquals("Marked S1 · E4 watched", said(TitleWrite.Tick(fourth, true)))
        assertEquals("Marked S1 · E4 not watched", said(TitleWrite.Tick(fourth, false)))
        assertEquals("Marked S1 · E4 rewatched", said(TitleWrite.Tick(fourth, true, run), dark))
        assertEquals(
            "the last tick ends it",
            "Finished rewatching Dark",
            said(TitleWrite.Tick(fourth, true, run), dark.copy(activeRun = null))
        )
        assertEquals("Marked season 2 watched", said(TitleWrite.Season(2)))
        assertEquals("Caught up on 2 aired episodes", said(TitleWrite.Show(), episodes = 2))
        assertEquals("Logged a reread of Dune", said(TitleWrite.StartRun(log = true), dune))
        assertEquals("Finished rereading Dune", said(TitleWrite.Run(run, LibraryRunPatch(finished = true)), dune))
        assertEquals("Severance: Watching", item(LibraryItemPatch(status = LibraryStatus.finished)))
        assertEquals("Rated 0 out of 10", item(LibraryItemPatch(rating = BigDecimal.ZERO)))
        assertEquals("Rating cleared", item(LibraryItemPatch(clear = listOf(Clear.rating))))
        assertEquals("Note removed", item(LibraryItemPatch(clear = listOf(Clear.notes))))
        assertEquals("At 43%", item(LibraryItemPatch(bookPercent = BigDecimal(43))))
        assertEquals("On chapter 113", item(LibraryItemPatch(mangaChapter = 113)))
        val stopped = Told.Wrote(TitleWrite.DeleteRun(run), Written(dark, undo), stopped = true)
        assertEquals("Stopped rewatching Dark", stopped.toast(words)?.message)
        assertEquals("Removed a rewatch of Dark", said(TitleWrite.DeleteRun(run), dark))
        val nothing = Told.Wrote(TitleWrite.Show(), Written(severance, null)).toast(words)
        assertEquals("Already caught up", nothing?.message)
        assertNull(nothing?.actionLabel)
    }

    @Test
    fun `a date alone stays its day, and a time is told in the user's own zone`() {
        val zone = ZoneId.of("America/New_York")
        val midnight = OffsetDateTime.parse("2026-12-26T00:00:00Z")
        assertEquals("Dec 26", shortDay(midnight, zone, Locale.US, timeKnown = false))
        assertEquals("Dec 25", shortDay(midnight, zone, Locale.US))
        assertEquals("Dec 26, 2026", day(midnight, zone, Locale.US, timeKnown = false, withTime = true))
        assertTrue(day(midnight, zone, Locale.US, withTime = true).startsWith("Dec 25, 2026, 7:00"))
        assertEquals("4:02", clock(242_000))
    }

    @Test
    fun `a title that is part of a World shows its strip, which opens the map, and another shows none`() {
        val alone = room(severance, severanceTitle)
        show(alone.copy(world = duneWorld))
        val strip = hasContentDescription("World: Dune, 2 of 5 finished")
        scrollTo(strip)
        compose.onNode(strip).performClick()
        assertEquals(listOf<Any?>("world"), told)
        content = alone
        compose.waitForIdle()
        compose.onNode(strip).assertDoesNotExist()
    }
}
