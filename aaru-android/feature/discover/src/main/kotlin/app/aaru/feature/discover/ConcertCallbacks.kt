package app.aaru.feature.discover

import app.aaru.api.generated.models.ConcertPerformer
import app.aaru.rules.ConcertRadius

/** Where to look. */
internal class NearCallbacks(
    val onCity: () -> Unit = {},
    val onMyLocation: () -> Unit = {},
    val onSavedPlace: () -> Unit = {},
    val onRadius: (ConcertRadius) -> Unit = {},
    val onAnywhere: (Boolean) -> Unit = {}
)

/** Whose concerts. */
internal class ArtistCallbacks(
    val onSearch: () -> Unit = {},
    val onPick: (ConcertPerformer) -> Unit = {},
    val onPickAll: (String) -> Unit = {}
)

/** What a list of concerts does. */
internal class ListedCallbacks(
    val onRetry: () -> Unit = {},
    val onMore: () -> Unit = {},
    val onTickets: (String) -> Unit = {}
)

/** What the user can do among the concerts. The empty defaults are for pictures. */
internal class ConcertCallbacks(
    val onRefresh: () -> Unit = {},
    val onArtists: () -> Unit = {},
    val near: NearCallbacks = NearCallbacks(),
    val artist: ArtistCallbacks = ArtistCallbacks(),
    val listed: ListedCallbacks = ListedCallbacks()
)
