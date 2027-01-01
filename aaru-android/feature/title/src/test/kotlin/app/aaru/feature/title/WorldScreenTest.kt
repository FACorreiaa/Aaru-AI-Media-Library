package app.aaru.feature.title

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.aaru.api.generated.models.WorldState
import app.aaru.data.CallResult
import app.aaru.design.AaruTheme
import java.util.UUID
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class WorldScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val done = mutableListOf<String>()

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { AaruTheme { Surface(content = content) } }
        compose.waitForIdle()
    }

    private fun screen(page: WorldPage) = show {
        WorldScreen(
            page,
            SnackbarHostState(),
            WorldCallbacks(
                onRetry = { done += "again" },
                onOpen = { title, lane -> done += "${title.key} $lane" },
                onShare = { done += "share ${it.name}" },
                onPlan = { done += "rest" }
            )
        )
    }

    private fun says(text: String) = compose.onNodeWithText(text)

    @Test
    fun `the strip says the World and how far the user is, and opens the map`() {
        show { WorldStrip(duneWorld, { done += "map" }) }
        compose.onNodeWithContentDescription("World: Dune, 2 of 5 finished").performClick()
        says("Books, Films, and Shows").assertExists()
        assertEquals(listOf("map"), done)
    }

    @Test
    fun `a title says its name, its year and where the user is with it`() {
        screen(WorldPage(duneWorld, loading = false))
        val spoken = listOf(
            "Dune, 1965, Read" to "b1 book",
            "Dune Messiah, 1969, not in your library, next in this row" to "b2 book",
            "Dune: Part One, 2021, Watched" to "f1 film",
            "Dune: Part Two, 2024, Watching, start here" to "f2 film",
            "Dune: Prophecy, 2024, side story, not in your library" to "s1 show"
        )
        spoken.forEach { (words) -> compose.onNodeWithContentDescription(words).performScrollTo().performClick() }
        assertEquals(spoken.map { it.second }, done)
    }

    @Test
    fun `it is read lane by lane, each under its own heading and count`() {
        screen(WorldPage(duneWorld, loading = false))
        val lanes = compose.onAllNodes(isHeading() and hasText(" of ", substring = true)).fetchSemanticsNodes()
            .map { lane -> lane.config[SemanticsProperties.Text].joinToString(" ") }
        assertEquals(listOf("Books 1 of 2", "Films 1 of 2", "Shows 0 of 1"), lanes)
        val tops = compose
            .onAllNodes((isHeading() and hasText(" of ", substring = true)) or isTile)
            .fetchSemanticsNodes()
            .map { it.boundsInRoot.top }
        assertEquals("what comes after is never higher", tops.sorted(), tops)
    }

    @Test
    fun `the rest is what is missing, and waits while it is being planned`() {
        screen(WorldPage(duneWorld, loading = false))
        says("Add the rest (2)").performScrollTo().performClick()
        says("Share my path").performScrollTo().performClick()
        assertEquals(listOf("rest", "share Dune"), done)
    }

    @Test
    fun `a World the user has all of has nothing to add`() {
        val all = duneWorld.lanes.map { lane ->
            lane.copy(titles = lane.titles.map { it.copy(libraryItemId = UUID(0, 1)) })
        }
        screen(WorldPage(duneWorld.copy(lanes = all), loading = false))
        compose.onAllNodesWithText("Add the rest", substring = true).fetchSemanticsNodes().let {
            assertEquals(0, it.size)
        }
    }

    @Test
    fun `the button takes no second tap while the rest is being planned`() {
        screen(WorldPage(duneWorld, loading = false, planning = true))
        compose.onNode(hasText("Add the rest (2)") and hasClickAction()).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun `a World that is being mapped says so`() {
        screen(WorldPage(mappingWorld))
        says("Mapping this world…").assertExists()
    }

    @Test
    fun `one still not mapped after all tries can be looked at again`() {
        screen(WorldPage(mappingWorld, loading = false))
        says("This world is still being mapped").assertExists()
        says("Try again").performClick()
        assertEquals(listOf("again"), done)
    }

    @Test
    fun `a title with no World says so`() {
        screen(WorldPage(mappingWorld.copy(state = WorldState.none), loading = false))
        says("No world here").assertExists()
    }

    @Test
    fun `a map that did not load is not an empty one`() {
        screen(WorldPage(loading = false, problem = CallResult.Offline))
        says("This world didn't load").assertExists()
        says("Try again").performClick()
        assertEquals(listOf("again"), done)
    }

    @Test
    fun `Worlds lists each with its count and what comes next`() {
        val opened = mutableListOf<UUID>()
        show { WorldsScreen(WorldsPage(myWorlds, loading = false), {}, { opened += it }, {}) }
        says("2 of 5").assertExists()
        says("Next: Dune: Part Two").assertExists()
        says("Finished").assertExists()
        says("Dune").performClick()
        assertEquals(listOf(UUID(0, 5)), opened)
    }

    @Test
    fun `no Worlds yet says when there will be`() {
        show { WorldsScreen(WorldsPage(emptyList(), loading = false), {}, {}, {}) }
        says("No worlds yet").assertExists()
    }

    @Test
    fun `the picture says each kind with a dot for each title`() {
        val words = ApplicationProvider.getApplicationContext<Context>().resources
        val card = duneWorld.card(words)
        assertEquals("Dune" to "2 of 5", card.name to card.count)
        assertEquals(
            listOf(
                CardLane("Books", listOf(true, false)),
                CardLane("Films", listOf(true, false)),
                CardLane("Shows", listOf(false))
            ),
            card.lanes
        )
    }

    @Test
    fun `the picture is kept where the app it is shared with can read it`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pictures = SharedPicture(context, StandardTestDispatcher(testScheduler))
        val uri = checkNotNull(pictures.save(ImageBitmap(1080, 1350)))
        assertEquals("content://${context.packageName}.shared/shared/aaru.png", uri.toString())
        val read = context.contentResolver.openInputStream(uri).use(BitmapFactory::decodeStream)
        assertEquals(1080 to 1350, read.width to read.height)
        @Suppress("DEPRECATION")
        val sent = checkNotNull(shareSheet(uri, "Share my path").getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
        @Suppress("DEPRECATION")
        assertEquals(uri, sent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        assertEquals("image/png", sent.type)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, sent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
        assertNotNull(sent.clipData)
    }

    private companion object {
        val isTile = SemanticsMatcher("a title of the map") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { ", " in it } == true
        }
    }
}
