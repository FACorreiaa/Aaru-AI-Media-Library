package app.aaru.feature.discover

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import app.aaru.api.generated.models.ImportJob
import app.aaru.data.CallResult
import app.aaru.design.AaruTheme
import app.aaru.rules.MediaKind
import app.aaru.shelf.CatalogTaps
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class KindScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private var shown by mutableStateOf(page(MediaKind.Book))
    private val on = KindCallbacks(
        KindPlaces(
            onBack = { did += "back" },
            onOpen = { did += "open $it" },
            onHit = { did += "show ${it.title}" },
            onSearch = { did += "search" },
            onLibrary = { did += "library $it" },
            onImport = { did += "import $it" }
        ),
        onRefresh = { did += "refresh" },
        onAdd = { did += "box" },
        cards = CatalogTaps(
            onHit = { did += "show ${it.title}" },
            onAdd = { card, status -> did += "add ${card.hit.title} $status" }
        )
    )

    private fun open(state: KindState) {
        shown = state
        compose.setContent {
            AaruTheme { KindScreen(shown, SnackbarHostState(), on, composer = { Text("the composer") }) }
        }
    }

    /** A status names its row, and stands on the cards as well. */
    private fun heading(text: String) = hasText(text) and isHeading()

    private fun scrollTo(text: String) =
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(text))

    @Test
    fun `the shelf comes first, opens its titles, and leads to the library on its status`() {
        open(page(MediaKind.Book))
        compose.onNodeWithText("Read this year").assertIsDisplayed()
        compose.onNodeWithText("23").assertIsDisplayed()
        compose.onNodeWithText("Piranesi").performClick()
        compose.onAllNodesWithText("See all").onFirst().performClick()
        listOf("On hold", "Read").forEach {
            compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(heading(it))
            compose.onNode(heading(it)).assertIsDisplayed()
        }
        assertEquals(listOf("open ${piranesi.id}", "library in_progress"), did)
    }

    @Test
    fun `then come the kind's rows, to be added from, and whose they are`() {
        open(page(MediaKind.Book))
        scrollTo("Trending books")
        compose.onNodeWithContentDescription("Add Project Hail Mary: Plan to read").performClick()
        scrollTo("Classics")
        compose.onNodeWithText("Dracula").performClick()
        scrollTo("Rows from Open Library")
        compose.onNodeWithText("New albums").assertDoesNotExist()
        assertEquals(listOf("add Project Hail Mary wishlist", "show Dracula"), did)
    }

    @Test
    fun `without a book the import box is on the page, and once there is one behind the plus`() {
        open(page(MediaKind.Book, listOf(rainbows)).run { copy(books = books?.copy(read = 0)) })
        compose.onNodeWithText("the composer").assertIsDisplayed()
        compose.onNodeWithText("Read this year").assertDoesNotExist()
        compose.onNodeWithText("No books on your shelf yet. Import a list above, or add one from the rows below.")
            .assertIsDisplayed()
        compose.onNodeWithContentDescription("Import books").assertDoesNotExist()
        compose.onNodeWithText("Have a Goodreads export? Import it").performClick()
        shown = page(MediaKind.Book)
        compose.onNodeWithText("the composer").assertDoesNotExist()
        compose.onNodeWithContentDescription("Import books").performClick()
        assertEquals(listOf("import null", "box"), did)
    }

    @Test
    fun `a capture that waits opens its review`() {
        open(page(MediaKind.Book, waiting = listOf(waits(1), waits(2, ImportJob.State.running))))
        compose.onNodeWithText("Matching titles…").assertIsDisplayed()
        compose.onNodeWithText("Add 7 · 2 need a pick").performClick()
        assertEquals(listOf("import ${waits(1).id}"), did)
    }

    @Test
    fun `music has its albums and no import, and manga says when there is none`() {
        open(page(MediaKind.Music))
        compose.onNode(heading("Listening")).assertIsDisplayed()
        compose.onNodeWithText("In Rainbows").assertIsDisplayed()
        compose.onNodeWithText("New albums").assertIsDisplayed()
        compose.onNodeWithContentDescription("Import books").assertDoesNotExist()
        shown = page(MediaKind.Manga)
        compose.onNodeWithText("No manga on your shelf yet. Add one from the rows below, or search.")
            .assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf("back"), did)
    }

    @Test
    fun `rows that did not load say so under the shelf, and can be tried again`() {
        open(page(MediaKind.Music, rows = RowsState(null, loading = false, CallResult.Offline)))
        compose.onNodeWithText("In Rainbows").assertIsDisplayed()
        compose.onNodeWithText("The catalog rows didn't load. Search still works.").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(listOf("refresh"), did)
    }
}
