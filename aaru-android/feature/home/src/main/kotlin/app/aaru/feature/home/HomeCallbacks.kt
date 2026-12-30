package app.aaru.feature.home

import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ContinueEntry
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.TonightFeedback.Verdict
import app.aaru.data.library.NowWrite
import app.aaru.rules.MediaKind
import app.aaru.rules.NowItem
import app.aaru.rules.Pick

/** A title from the catalog to add, as what. */
internal data class Adding(val hit: CatalogHit, val kind: MediaKind, val status: LibraryStatus)

/** Marking the next episode, its season or the whole title, and setting one of Tonight's two aside. */
internal class MarkCallbacks(
    val onTick: (ContinueEntry) -> Unit = {},
    val onSeason: (ContinueEntry) -> Unit = {},
    val onSetAside: (Pick, Verdict) -> Unit = { _, _ -> },
    val onWatched: (LibraryEntry) -> Unit = {}
)

/** An airing seen up close, or null to close it, and its mark. */
internal class AiringCallbacks(
    val onOpen: (CalendarEntry?) -> Unit = {},
    val onMark: (CalendarEntry, Boolean) -> Unit = { _, _ -> }
)

/** A title out there: to the library, or to a list. */
internal class DiscoverCallbacks(val onAdd: (Adding) -> Unit = {}, val onList: (CatalogHit) -> Unit = {})

internal class HomeCallbacks(
    val to: HomePlaces = HomePlaces(),
    val onRefresh: () -> Unit = {},
    val marks: MarkCallbacks = MarkCallbacks(),
    val onStep: (NowItem, NowWrite) -> Unit = { _, _ -> },
    val discover: DiscoverCallbacks = DiscoverCallbacks(),
    val airing: AiringCallbacks = AiringCallbacks()
)
