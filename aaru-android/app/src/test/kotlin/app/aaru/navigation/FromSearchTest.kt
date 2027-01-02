package app.aaru.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.SportEntityKind
import app.aaru.rules.AppLink
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Test

class FromSearchTest {
    /** A page that is opened on a stack without an entry for it closes the app. */
    @Test
    fun `a title found in Search leads to its graph, its World, its chain's import, and the list that makes`() {
        val stack = NavBackStack<NavKey>(Tabs)
        val screens = entryProvider<NavKey> { fromSearch(stack, onRemoved = {}) }
        val id = UUID(0, 1).toString()
        val places = listOf(
            Search(),
            TitlePage(id),
            CatalogTitle(CatalogHit(MediaType.movie, "Dune", false, ExternalIds(tmdb = "438631"))),
            TitleGraph(id),
            WorldPage(id),
            ListGraph(id),
            ImportPage(id),
            ListPage(id),
            History
        )
        assertEquals(places.size, places.map(screens).distinctBy { it.contentKey }.size)
    }

    @Test
    fun `every place a link leads to has a page over the tabs, and so has what follows it`() {
        val stack = NavBackStack<NavKey>(Tabs)
        val screens = entryProvider<NavKey> { overTabs(stack, onRemoved = {}) }
        val pages = listOf(AppLink.Title(UUID(0, 1)), AppLink.Sport("2052711")).map { it.page }
        assertEquals(listOf(TitlePage(UUID(0, 1).toString()), SportEventPage("2052711")), pages)
        val follow = SportEntityPage(SportEntityKind.team, "133604", "Arsenal")
        (pages + follow).forEach { screens(it) }
    }

    @Test
    fun `all that the assistant's card leads to opens over the tabs`() {
        val stack = NavBackStack<NavKey>(Tabs)
        val screens = entryProvider<NavKey> { fromSearch(stack, onRemoved = {}) }
        val to = assistantPlaces(stack)
        to.onOpen(UUID(0, 1))
        to.onHit(CatalogHit(MediaType.movie, "Dune", false, ExternalIds(tmdb = "438631")))
        to.onImport(UUID(0, 2))
        to.onHistory()
        val opened = stack.drop(1)
        val pages = listOf(TitlePage::class, CatalogTitle::class, ImportPage::class, History::class)
        assertEquals(pages, opened.map { it::class })
        opened.forEach { screens(it) }
    }
}
