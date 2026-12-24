package app.aaru.navigation

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.MediaType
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
}
