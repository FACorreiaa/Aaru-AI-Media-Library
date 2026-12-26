package app.aaru.feature.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import app.aaru.api.generated.models.Action
import app.aaru.data.CallResult
import app.aaru.design.AaruTheme
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
class SettingsScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val full = HistoryState(actions, at = now)

    private fun show(screen: @Composable () -> Unit) = compose.setContent { AaruTheme { screen() } }

    private fun history(state: HistoryState, on: HistoryCallbacks = HistoryCallbacks()) =
        show { HistoryScreen(state, SnackbarHostState(), on) }

    private fun capture(name: String, screen: @Composable () -> Unit) {
        show(screen)
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private fun picture(name: String, state: HistoryState) =
        capture("history-$name") { HistoryScreen(state, SnackbarHostState(), HistoryCallbacks()) }

    @Test
    fun `an undo is asked about first, with how much it puts back`() {
        val undone = mutableListOf<Action>()
        history(full, HistoryCallbacks(onUndo = { undone += it }))
        compose.onNodeWithContentDescription("Undo: Removed Arrival").performClick()
        compose.onNodeWithText("This puts it back as it was before.").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNodeWithContentDescription("Undo: Imported 412 titles from Trakt").performClick()
        compose.onNodeWithText("Undo “Imported 412 titles from Trakt”?").assertExists()
        compose.onNodeWithText("This puts back 412 titles as they were before.").assertExists()
        assertEquals(emptyList<Action>(), undone)
        compose.onNode(hasText("Undo") and hasAnyAncestor(isDialog()))
            .performClick()
        assertEquals(listOf(imported), undone)
    }

    @Test
    fun `what is undone, and an undo, have no button`() {
        history(full)
        compose.onNodeWithContentDescription("Undo: Added Inception to Plan to watch").assertDoesNotExist()
        compose.onNodeWithContentDescription("Undo: Undid: Added Inception to Plan to watch").assertDoesNotExist()
    }

    @Test
    fun `a new action shows at the top, and one read further down is not lost to it`() {
        val many = (10L..40L).map { action(it, "add", "Added $it", Duration.ofHours(it)) }
        var state by mutableStateOf(HistoryState(many, at = now))
        show { HistoryScreen(state, SnackbarHostState(), HistoryCallbacks()) }
        state = state.copy(actions = listOf(removed) + many)
        compose.onNodeWithText("Removed Arrival").assertIsDisplayed()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Added 40"))
        state = state.copy(actions = listOf(imported, removed) + many)
        compose.onNodeWithText("Added 40").assertIsDisplayed()
    }

    @Test
    fun `a list read further down is still there when the screen comes back`() {
        val many = (10L..40L).map { action(it, "add", "Added $it", Duration.ofHours(it)) }
        val back = StateRestorationTester(compose)
        back.setContent {
            AaruTheme { HistoryScreen(HistoryState(many, at = now), SnackbarHostState(), HistoryCallbacks()) }
        }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Added 40"))
        back.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Added 40").assertIsDisplayed()
    }

    @Test
    fun `history, light`() = picture("light", full)

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi", fontScale = 2f)
    fun `history, dark, text at 200 percent`() = picture("dark-large-text", full.copy(undoing = removed.id))

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-mdpi")
    fun `history on a tablet`() = picture("tablet-dark", full)

    @Test
    fun `nothing yet`() = picture("empty", HistoryState(emptyList(), at = now))

    @Test
    fun `it did not load`() = picture("offline", HistoryState(failed = CallResult.Offline))

    @Test
    fun `more, light`() = capture("more-light") { MoreScreen(onImport = {}, onHistory = {}) }
}
