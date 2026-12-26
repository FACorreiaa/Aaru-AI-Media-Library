package app.aaru.navigation

import androidx.navigation3.runtime.NavKey
import app.aaru.api.AaruJson
import app.aaru.api.generated.models.CatalogHit
import app.aaru.rules.MediaKind
import app.aaru.rules.NowGroup
import kotlinx.serialization.Serializable

/** The signed-in frame with its tabs, under whatever covers all of it. */
@Serializable
internal data object Tabs : NavKey

/** What is found is added to the library, or to the [list] with that UUID. */
@Serializable
internal data class Search(val list: String? = null) : NavKey

/** A tab's first screen. */
@Serializable
internal data class TabStart(val tab: AppTab) : NavKey

/** One Now group's page, in the Library tab. */
@Serializable
internal data class NowPage(val group: NowGroup, val kind: MediaKind?, val backlog: Boolean) : NavKey

/** The page of a search result that is not in the library. [hit] is the `CatalogHit` as JSON, which survives the app. */
@Serializable
internal data class CatalogTitle(val hit: String) : NavKey {
    constructor(hit: CatalogHit) : this(AaruJson.encodeToString(hit))

    fun read(): CatalogHit = AaruJson.decodeFromString(hit)
}

/** Every list the user has, over whichever tab it was opened from. */
@Serializable
internal data object ListsPage : NavKey

/** One list. [id] is a UUID. */
@Serializable
internal data class ListPage(val id: String) : NavKey

/** Every library write, with Undo. */
@Serializable
internal data object History : NavKey

/** A library item's own page, over whichever tab it was opened from. [id] is a UUID. */
@Serializable
internal data class TitlePage(val id: String) : NavKey
