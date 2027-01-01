package app.aaru.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.MediaType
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
}
