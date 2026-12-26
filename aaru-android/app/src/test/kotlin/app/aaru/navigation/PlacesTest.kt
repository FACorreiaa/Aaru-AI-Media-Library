package app.aaru.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.MediaType
import app.aaru.feature.search.SearchPurpose
import app.aaru.rules.MediaKind
import java.util.UUID
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class PlacesTest {
    @Test
    fun `a search result comes back whole when the app does`() {
        val hit = CatalogHit(MediaType.movie, "Amélie “2”", false, ExternalIds(tmdb = "194"), year = 2001)
        val saved = Json.encodeToString(CatalogTitle(hit))
        assertEquals(hit, Json.decodeFromString<CatalogTitle>(saved).read())
    }

    @Test
    fun `a search says what it is for, also after the app was closed`() {
        val id = UUID(0, 9)
        val row = Search(row = Search.Row(id.toString(), 3, "Dune “2”", null, MediaKind.Show))
        val back = Json.decodeFromString<Search>(Json.encodeToString(row))
        assertEquals(SearchPurpose.Import(id, 3, "Dune “2”", null, MediaKind.Show), back.purpose)
        assertEquals(SearchPurpose.List(id), Search(list = id.toString()).purpose)
        assertEquals(SearchPurpose.Library, Search().purpose)
    }

    @Test
    fun `an import takes the place of the page that began it, unless that was left`() {
        val stack = NavBackStack<NavKey>(ImportsPage, CatPage)
        val began = ImportPage(UUID(0, 9).toString())
        stack.replace(CatPage, began)
        assertEquals(listOf(ImportsPage, began), stack.toList())
        stack.replace(CatPage, StremioPage)
        assertEquals(listOf(ImportsPage, began), stack.toList())
    }
}
