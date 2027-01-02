package app.aaru.navigation

import androidx.navigation3.runtime.NavKey
import app.aaru.api.AaruJson
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.SportEntityKind
import app.aaru.feature.search.SearchPurpose
import app.aaru.feature.settings.MorePage
import app.aaru.rules.MediaKind
import app.aaru.rules.NowGroup
import java.util.UUID
import kotlinx.serialization.Serializable

/** The signed-in frame with its tabs, under whatever covers all of it. */
@Serializable
internal data object Tabs : NavKey

/** A new account's first run, in place of the tabs. */
@Serializable
internal data object FirstRunPage : NavKey

/** What is found is added to the library, to the [list] with that UUID, or is what an import's [row] means. */
@Serializable
data class Search(val list: String? = null, val row: Row? = null) : NavKey {
    /** What the row says of its title. [id] is the import's UUID. */
    @Serializable
    data class Row(val id: String, val index: Int, val title: String, val year: Int?, val kind: MediaKind?)

    internal val purpose: SearchPurpose
        get() = when {
            list != null -> SearchPurpose.List(UUID.fromString(list))
            row != null -> row.run { SearchPurpose.Import(UUID.fromString(id), index, title, year, kind) }
            else -> SearchPurpose.Library
        }
}

/** A tab's first screen. */
@Serializable
internal data class TabStart(val tab: AppTab) : NavKey

/** One Now group's page, in the Library tab. */
@Serializable
internal data class NowPage(val group: NowGroup, val kind: MediaKind?, val backlog: Boolean) : NavKey

/** Books, Manga or Music, over the More tab. */
@Serializable
internal data class KindPage(val kind: MediaKind) : NavKey

/** What the user follows in Sports: days and tables, over the More tab. */
@Serializable
internal data object SportsHome : NavKey

/** One match or card, by the provider's id. */
@Serializable
internal data class SportEventPage(val id: String) : NavKey

/** One league, team or player. [name] is what it is called until its page is there. */
@Serializable
internal data class SportEntityPage(val kind: SportEntityKind, val id: String, val name: String) : NavKey

/** Finding leagues, teams and players to follow. */
@Serializable
internal data object SportsFindPage : NavKey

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

/** Every way to bring a history in, and every import there was. */
@Serializable
internal data object ImportsPage : NavKey

/** One import: its progress, its plan, or what came of it. [id] is a UUID. */
@Serializable
internal data class ImportPage(val id: String) : NavKey

/** Pogdesign CAT's calendar, or its shows by name. */
@Serializable
internal data object CatPage : NavKey

/** The code to approve on stremio.com. */
@Serializable
internal data object StremioPage : NavKey

/** Every library write, with Undo. */
@Serializable
internal data object History : NavKey

/** The export of what Aaru holds, and the way to AI data sharing. */
@Serializable
internal data object YourDataPage : NavKey

/** Whether Aaru may send the user's data to its AI provider. */
@Serializable
internal data object SharingPage : NavKey

/** Every chat with Aaru. */
@Serializable
internal data object ChatsPage : NavKey

/** One of them, to read. [id] is a UUID. */
@Serializable
internal data class StoredChatPage(val id: String) : NavKey

/** Signing out, and the way to delete the account. */
@Serializable
internal data object AccountPage : NavKey

/** Deleting the account. */
@Serializable
internal data object DeleteAccountPage : NavKey

/** A library item's own page, over whichever tab it was opened from. [id] is a UUID. */
@Serializable
internal data class TitlePage(val id: String) : NavKey

/** The relation graph of a title, by the title's own id, a UUID. */
@Serializable
internal data class TitleGraph(val id: String) : NavKey

/** A list drawn in its order. [id] is a UUID. */
@Serializable
internal data class ListGraph(val id: String) : NavKey

/** Every World the user has a title in, over the More tab. */
@Serializable
internal data object WorldsHome : NavKey

/** The World that a title is part of, by the title's own id, a UUID. */
@Serializable
internal data class WorldPage(val id: String) : NavKey

/** Where a row of the More tab leads. */
internal val MorePage.key: NavKey
    get() = when (this) {
        MorePage.Sports -> SportsHome
        MorePage.Worlds -> WorldsHome
        MorePage.Import -> ImportsPage
        MorePage.History -> History
        MorePage.Data -> YourDataPage
        MorePage.Account -> AccountPage
    }
