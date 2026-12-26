package app.aaru.feature.lists

import android.view.View
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import app.aaru.api.generated.models.ListDetail
import app.aaru.data.CallResult
import app.aaru.data.library.Shelf
import app.aaru.data.lists.ListsIndex
import app.aaru.design.AaruTheme
import app.aaru.shelf.AddToListContent
import app.aaru.shelf.AddToListState
import app.aaru.shelf.Listable
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Each state at the widths, looks and text sizes it has to hold: `src/test/screenshots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ListsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun capture(name: String, tap: String? = null, screen: @Composable () -> Unit) {
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            AaruTheme { Surface(content = screen) }
        }
        // Not a touch: its ripple would be in the picture, and sparkles at random.
        if (tap != null) compose.onNodeWithText(tap).performSemanticsAction(SemanticsActions.OnClick)
        // Without a second frame the title's sheet comes out blank most of the time. Why only that one is not known.
        compose.runOnIdle { view.invalidate() }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private fun lists(name: String, index: ListsIndex = ListsIndex(summaries)) = capture("lists-$name") {
        ListsScreen(ListsState(index), TextFieldState(), SnackbarHostState(), ListsCallbacks())
    }

    private fun list(
        name: String,
        detail: ListDetail? = friday,
        problem: CallResult.Failure? = null,
        tap: String? = null
    ) = capture("list-$name", tap) {
        val state = ListState(now, detail?.let { openList(it, Shelf(), "") }, loading = false, problem = problem)
        ListScreen(state, TextFieldState(), SnackbarHostState(), ListCallbacks())
    }

    @Test
    @Config(qualifiers = LIGHT)
    fun `the lists`() = lists("light")

    @Test
    @Config(qualifiers = DARK, fontScale = 2f)
    fun `the lists, text at 200 percent, offline`() =
        lists("dark-large-text", ListsIndex(summaries, problem = CallResult.Offline))

    @Test
    @Config(qualifiers = LIGHT)
    fun `no lists yet`() = lists("empty", ListsIndex(emptyList()))

    @Test
    @Config(qualifiers = DARK)
    fun `the lists did not load`() = lists("failed", ListsIndex(problem = CallResult.Offline))

    @Test
    @Config(qualifiers = LIGHT)
    fun `a list`() = list("light")

    @Test
    @Config(qualifiers = DARK, fontScale = 2f)
    fun `a list, text at 200 percent`() = list("dark-large-text")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-notnight-mdpi")
    fun `a list on a tablet`() = list("tablet")

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-notnight-420dpi")
    fun `a list on a phone on its side`() = list("landscape", problem = CallResult.Offline)

    @Test
    @Config(qualifiers = DARK)
    fun `a list being edited`() = list("edited-dark", tap = "Edit")

    @Test
    @Config(qualifiers = LIGHT)
    fun `a list by step`() = list("steps-light", hickman)

    @Test
    @Config(qualifiers = DARK, fontScale = 2f)
    fun `a list by step, text at 200 percent`() = list("steps-dark-large-text", hickman)

    @Test
    @Config(qualifiers = LIGHT)
    fun `an empty list`() = list("empty", bookClub)

    @Test
    @Config(qualifiers = LIGHT)
    fun `a list that did not load`() = list("failed", detail = null, problem = CallResult.Refused("No such list."))

    @Test
    @Config(qualifiers = LIGHT)
    fun `what can be done with a title on a list`() = capture("member-sheet") {
        val list = openList(friday, Shelf(), "")
        MemberSheetContent(list.members.first(), list.members, MemberCallbacks())
    }

    @Test
    @Config(qualifiers = LIGHT)
    fun `putting a title on a list`() = capture("add-to-list") {
        AddToListContent(
            AddToListState(
                Listable(severance),
                ListsIndex(summaries),
                holding = setOf(friday.id),
                working = setOf(bookClub.id),
                problem = CallResult.Offline
            ),
            onAdd = {},
            onNew = {},
            onRetry = {}
        )
    }

    private companion object {
        const val LIGHT = "w411dp-h891dp-notnight-420dpi"
        const val DARK = "w411dp-h891dp-night-420dpi"
    }
}
