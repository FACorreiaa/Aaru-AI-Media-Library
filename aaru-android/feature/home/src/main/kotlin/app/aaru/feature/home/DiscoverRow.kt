package app.aaru.feature.home

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.aaru.rules.key
import app.aaru.shelf.CardRow
import app.aaru.shelf.CardSizes
import app.aaru.shelf.CatalogPoster
import app.aaru.shelf.CatalogTaps

/** One row of what is out there, the same for everyone (DISC-001). Its name and note are the server's. */
@Composable
internal fun DiscoverRowOf(shelf: DiscoverShelf, sizes: CardSizes, on: HomeCallbacks) {
    val taps = CatalogTaps(on.to.onOpen, on.to.onHit, on.discover.onAdd, on.discover.onList)
    CardRow(shelf.row.title, shelf.cards, { it.hit.key }, note = shelf.row.note) {
        CatalogPoster(it, taps, Modifier.width(sizes.poster))
    }
}
