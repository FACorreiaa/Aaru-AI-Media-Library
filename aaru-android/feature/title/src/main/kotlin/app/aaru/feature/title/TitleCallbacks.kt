package app.aaru.feature.title

import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryItemPatch
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.TreeNode
import app.aaru.data.title.TitleWrite
import java.math.BigDecimal

/** What the user can do on the page. The empty defaults, here and below, are for previews and pictures. */
internal class TitleCallbacks(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val ways: WaysOn = WaysOn(),
    val item: ItemCallbacks = ItemCallbacks(),
    val episodes: EpisodeCallbacks = EpisodeCallbacks(),
    val again: AgainCallbacks = AgainCallbacks()
)

/** What leads to another page: [onOpenPage] in the browser, [related], [onTree] and [onWorld] in the app. */
internal class WaysOn(
    val onOpenPage: (String) -> Unit = {},
    val related: RelatedCallbacks = RelatedCallbacks(),
    val onTree: (TreeNode) -> Unit = {},
    val onWorld: () -> Unit = {}
)

internal class ItemCallbacks(
    val onStatus: (LibraryStatus) -> Unit = {},
    val onRate: (BigDecimal?) -> Unit = {},
    val onNote: (String) -> Unit = {},
    val onChange: (LibraryItemPatch) -> Unit = {},
    val onList: () -> Unit = {},
    val onRemove: () -> Unit = {}
)

internal class EpisodeCallbacks(
    val onTick: (EpisodeRef) -> Unit = {},
    val onSeason: (Int) -> Unit = {},
    val onShow: () -> Unit = {}
)

/** Rewatching and rereading (LIB-008). */
internal class AgainCallbacks(val onWrite: (TitleWrite) -> Unit = {}, val onShowFirst: (Boolean) -> Unit = {})

/** Which seasons list their episodes, and what a tap on one's arrow or on an episode does. */
internal class SeasonsView(val open: Set<Int>, val onOpen: (Int) -> Unit, val onEpisode: (EpisodeRef) -> Unit)
