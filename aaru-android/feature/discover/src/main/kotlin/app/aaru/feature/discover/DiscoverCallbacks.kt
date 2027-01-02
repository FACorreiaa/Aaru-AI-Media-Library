package app.aaru.feature.discover

import app.aaru.design.MediaChoice
import app.aaru.rules.MediaKind
import app.aaru.rules.SeasonKind
import app.aaru.shelf.CatalogTaps

/** Discover's three views: the rows, the week by channel, and one season at a time. */
internal enum class DiscoverSection { Today, OnAir, Seasons }

/** [known] is what the user has of what the three show. [kind] narrows Today; null shows every kind. */
internal data class DiscoverState(
    val today: RowsState,
    val onAir: OnAirState,
    val seasons: SeasonsState,
    val known: Known = Known(),
    val kind: MediaKind? = null,
    val hasSports: Boolean = false
)

/**
 * [onKind] narrows the rows, or opens the page that books, manga, music and sports have. [onSeasons] opens the
 * seasons of anime.
 */
internal class TodayCallbacks(
    val onRefresh: () -> Unit = {},
    val onKind: (MediaChoice) -> Unit = {},
    val onSeasons: () -> Unit = {}
)

/** [onWatch] opens the page of every way to watch a show. */
internal class OnAirCallbacks(val onRefresh: () -> Unit = {}, val onWatch: (String) -> Unit = {})

/** [onStep] goes to the season so many from this one. */
internal class SeasonCallbacks(
    val onKind: (SeasonKind) -> Unit = {},
    val onStep: (Int) -> Unit = {},
    val onMore: () -> Unit = {},
    val onRefresh: () -> Unit = {}
)

internal class DiscoverCallbacks(
    val onSection: (DiscoverSection) -> Unit = {},
    val onSearch: () -> Unit = {},
    val cards: CatalogTaps = CatalogTaps(),
    val today: TodayCallbacks = TodayCallbacks(),
    val onAir: OnAirCallbacks = OnAirCallbacks(),
    val seasons: SeasonCallbacks = SeasonCallbacks()
)
