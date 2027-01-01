package app.aaru.feature.title

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.TitleTree
import app.aaru.api.generated.models.TreeBranchKind
import app.aaru.design.AaruTheme
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class TreePanelTest {
    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<String>()

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { AaruTheme { Surface(content = content) } }
        compose.waitForIdle()
    }

    private fun panel(tree: TitleTree = duneTree) = show { TreePanel(tree, { opened += it.key }) }

    private fun tile(spoken: String) = compose.onNodeWithContentDescription(spoken)

    @Test
    fun `each tile says what it is and opens, but the title itself leads nowhere`() {
        panel()
        tile("Dune: Part One, 2021, Watched, this title").assertHasNoClickAction()
        tile("Dune: Part Two, 2024, Plan to watch").performScrollTo().performClick()
        tile("Arrival, 2016, best known, Watched").performScrollTo().performClick()
        tile("Blade Runner 2049, 2017, best known, not in your library").performScrollTo().performClick()
        assertEquals(listOf("Dune: Part Two", "Arrival", "Blade Runner 2049"), opened)
    }

    @Test
    fun `a phone shows one person at a time, and always the series and the adaptations`() {
        panel()
        compose.onNodeWithText("All").assertDoesNotExist()
        compose.onNodeWithText("Director").assertIsSelected()
        compose.onNodeWithText("Director · Denis Villeneuve").assertExists()
        compose.onNodeWithText("Lead · Timothée Chalamet").assertDoesNotExist()
        compose.onNodeWithText("2nd").performClick()
        compose.onNodeWithText("Director").assertIsNotSelected()
        compose.onNodeWithText("Director · Denis Villeneuve").assertDoesNotExist()
        listOf("Also starring · Rebecca Ferguson", "Series", "Adaptations")
            .forEach { compose.onNodeWithText(it).assertExists() }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-notnight-mdpi")
    fun `a tablet starts with everybody`() {
        panel()
        compose.onNodeWithText("All").assertIsSelected()
        compose.onNodeWithText("Director · Denis Villeneuve").assertExists()
        compose.onNodeWithText("Lead").performClick()
        compose.onNodeWithText("Director · Denis Villeneuve").assertDoesNotExist()
        compose.onNodeWithText("Lead · Timothée Chalamet").assertExists()
    }

    @Test
    fun `one person is no choice`() {
        panel(duneTree.copy(branches = duneTree.branches.filter { it.kind != TreeBranchKind.director }.drop(1)))
        compose.onNodeWithText("Also starring · Rebecca Ferguson").assertExists()
        compose.onNodeWithText("2nd").assertDoesNotExist()
    }

    @Test
    fun `the sheet after a finish says what it is, and its tiles arrive`() {
        show { TreeSheetContent("Dune: Part One", duneTree, { opened += it.key }) }
        compose.onNodeWithText("Where Dune: Part One leads: who made it, and what comes after.").assertIsDisplayed()
        tile("Dune: Part Two, 2024, Plan to watch").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(listOf("Dune: Part Two"), opened)
    }

    @Test
    fun `a title of the library opens its page there, and another the catalog's`() {
        val items = mutableListOf<UUID>()
        val hits = mutableListOf<CatalogHit>()
        val places = TitlePlaces({}, {}, onOpen = { items += it }, onHit = { hits += it }, StoryPlaces({}, {}), {})
        duneTree.branches.first().nodes.forEach(places::open)
        assertEquals(listOf(dunePartTwoItem), items)
        assertEquals(listOf("Arrival", "Blade Runner 2049"), hits.map { it.title })
    }
}
