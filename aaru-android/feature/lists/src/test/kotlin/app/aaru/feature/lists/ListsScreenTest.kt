package app.aaru.feature.lists

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.MediaType
import app.aaru.data.CallResult
import app.aaru.data.library.Shelf
import app.aaru.data.lists.ListsIndex
import app.aaru.design.AaruTheme
import app.aaru.rules.moved
import app.aaru.shelf.AddToListContent
import app.aaru.shelf.AddToListState
import app.aaru.shelf.Listable
import app.aaru.shelf.NameSaving
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class ListsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private var detail by mutableStateOf(friday)

    private fun show(screen: @Composable () -> Unit) = compose.setContent { AaruTheme(content = screen) }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun name(id: UUID?) = detail.items.find { it.title.id == id }?.title?.title

    private val members = MemberCallbacks(
        onOpen = { did += "open ${it.item.title.title}" },
        onAdd = { member, status -> did += "add ${member.item.title.title} $status" },
        onRemove = { did += "remove ${it.item.title.title}" },
        onMove = { member, before ->
            did += "${member.item.title.title} before ${name(before)}"
            detail = detail.copy(items = detail.items.moved(member.id, before))
        }
    )

    private fun list(words: String = "") = show {
        val state = ListState(now, openList(detail, Shelf(), words), words, loading = false)
        ListScreen(
            state,
            TextFieldState(words),
            SnackbarHostState(),
            ListCallbacks(onGraph = {
                did += "graph"
            }, members = members)
        )
    }

    private fun hold(text: String) = compose.onNodeWithText(text).performTouchInput { longClick() }

    @Test
    fun `a list opens, is renamed, and is deleted only once that is confirmed`() {
        var naming by mutableStateOf<Naming?>(null)
        show {
            ListsScreen(
                ListsState(ListsIndex(summaries), naming = naming),
                TextFieldState(),
                SnackbarHostState(),
                ListsCallbacks(
                    onOpen = { did += "open ${it.name}" },
                    onName = { naming = it },
                    onSave = { did += "save $it" },
                    onDelete = { did += "delete ${it.name}" }
                )
            )
        }
        compose.onNodeWithText("1 title").assertExists()
        tap("Friday nights")
        val more = compose.onNodeWithContentDescription("What to do with Friday nights")
        more.performClick()
        tap("Rename…")
        val field = compose.onNode(hasSetTextAction() and hasText("Friday nights"))
        field.performTextReplacement("  ")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNode(hasSetTextAction() and hasText("Name")).performTextReplacement(" Fridays ")
        naming = naming?.copy(saving = NameSaving(problem = CallResult.Refused("Not now.")))
        compose.onNodeWithText("Not now.").assertExists()
        tap("Save")
        tap("Cancel")
        more.performClick()
        tap("Delete…")
        assertEquals(listOf("open Friday nights", "save Fridays"), did)
        tap("Delete list")
        assertEquals("delete Friday nights", did.last())
    }

    @Test
    fun `a title opens, and only one outside the library is added`() {
        list()
        tap("Severance")
        compose.onNodeWithContentDescription("Add Severance: Plan to watch").assertDoesNotExist()
        compose.onNodeWithContentDescription("Add Arrival: Plan to watch").performClick()
        assertEquals(listOf("open Severance", "add Arrival ${LibraryStatus.wishlist}"), did)
    }

    @Test
    fun `a title moves by one from its sheet, and not past the ends`() {
        list()
        hold("Severance")
        compose.onNodeWithText("Move up").assertIsNotEnabled()
        tap("Move down")
        hold("The Wire")
        compose.onNodeWithText("Move down").assertIsNotEnabled()
        tap("Move up")
        hold("Arrival")
        tap("Remove from list")
        assertEquals(listOf("Severance before Slow Horses", "The Wire before In Rainbows", "remove Arrival"), did)
    }

    @Test
    fun `nothing is moved among only some of the titles`() {
        list("s")
        hold("Severance")
        compose.onNodeWithText("Remove from list").assertExists()
        compose.onNodeWithText("Move down").assertDoesNotExist()
    }

    @Test
    fun `a row is dragged where it is dropped`() {
        list()
        tap("Edit")
        fun top(title: String) = compose.onNodeWithText(title).fetchSemanticsNode().boundsInRoot
        fun middle(title: String) =
            compose.onNodeWithContentDescription("Remove $title from the list").fetchSemanticsNode().boundsInRoot.center
        val from = middle("Severance")
        val to = middle("Slow Horses")
        val x = compose.onRoot().fetchSemanticsNode().size.width - 40f
        compose.onRoot().performTouchInput {
            down(Offset(x, from.y))
            repeat(20) { moveBy(Offset(0f, (to.y - from.y + 60f) / 20)) }
            up()
        }
        compose.waitForIdle()
        assertEquals(listOf("Severance before In Rainbows"), did)
        assertTrue(top("Severance").top > top("Slow Horses").top)
        compose.onNodeWithContentDescription("Remove Arrival from the list").performClick()
        assertEquals("remove Arrival", did.last())
    }

    @Test
    fun `TalkBack moves a row by its actions`() {
        list()
        tap("Edit")
        val acts = SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)
        fun actions(title: String) = compose.onNode(acts and hasAnyDescendant(hasText(title)))
            .fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Move down"), actions("Severance").map { it.label })
        compose.runOnIdle { actions("Arrival").first { it.label == "Move up" }.action() }
        assertEquals(listOf("Arrival before Severance"), did)
    }

    @Test
    fun `a planned list opens on its steps, and is edited in its order`() {
        detail = hickman
        list()
        compose.onNodeWithText("1. The Fantastic Four").assertExists()
        compose.onNodeWithText("Start here").assertExists()
        compose.onNodeWithText("Edit").assertDoesNotExist()
        tap("Order")
        compose.onNodeWithText("1. The Fantastic Four").assertDoesNotExist()
        compose.onNodeWithText("Edit").assertExists()
    }

    @Test
    fun `every list with titles has a graph, also one without steps`() {
        list()
        compose.onNodeWithContentDescription("Graph").performClick()
        assertEquals(listOf("graph"), did)
        detail = friday.copy(items = emptyList())
        compose.onNodeWithContentDescription("Graph").assertDoesNotExist()
    }

    @Test
    fun `the sheet adds to a list that does not have the title`() {
        val title = Listable(MediaRef(MediaType.show, titleId = severance.id), "Severance")
        show {
            AddToListContent(
                AddToListState(title, ListsIndex(summaries), holding = setOf(friday.id)),
                onAdd = { did += "add to $it" },
                onNew = { did += "new" },
                onRetry = {}
            )
        }
        compose.onNodeWithText("Add “Severance” to a list").assertExists()
        compose.onNodeWithText("Friday nights").assertIsNotEnabled()
        tap("Book club")
        tap("New list…")
        assertEquals(listOf("add to ${bookClub.id}", "new"), did)
    }
}
