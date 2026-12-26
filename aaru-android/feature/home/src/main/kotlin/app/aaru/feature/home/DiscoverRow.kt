package app.aaru.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.AddTitle
import app.aaru.design.ArtChip
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.R as Design
import app.aaru.design.noun
import app.aaru.rules.MediaKind
import app.aaru.rules.key

/** One row of what is out there, the same for everyone (DISC-001). Its name and note are the server's. */
@Composable
internal fun DiscoverRowOf(shelf: DiscoverShelf, sizes: CardSizes, on: HomeCallbacks) =
    HomeRow(shelf.row.title, shelf.cards, { it.hit.key }, note = shelf.row.note) { card ->
        HitCard(
            card,
            sizes.poster,
            onOpen = { card.item?.let(on.to.onOpen) ?: on.to.onHit(card.hit) },
            onAdd = { on.discover.onAdd(Adding(card.hit, card.kind, it)) },
            onList = { on.discover.onList(card.hit) }
        )
    }

@Composable
private fun HitCard(
    card: DiscoverCard,
    width: Dp,
    onOpen: () -> Unit,
    onAdd: (LibraryStatus) -> Unit,
    onList: () -> Unit
) {
    val hit = card.hit
    Box(Modifier.width(width)) {
        Column(
            Modifier
                .clip(MaterialTheme.shapes.medium)
                .opens(onOpen),
            verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
        ) {
            Box(contentAlignment = Alignment.BottomStart) {
                Poster(hit.posterUrl, card.kind, Modifier.fillMaxWidth())
                chipWords(card)?.let { ArtChip(it) }
            }
            CardName(hit.title, Modifier.padding(top = 2.dp))
            hit.byline?.let { Muted(it, small = true, lines = 1) }
        }
        Corner(card, onAdd, onList, Modifier.align(Alignment.TopEnd))
    }
}

/** When it is out, else what tells it from the others in its row: an anime film, an album's year. */
@Composable
private fun chipWords(card: DiscoverCard): String? = when {
    card.release != null -> releaseWords(card.release)
    card.kind == MediaKind.Anime && card.hit.type == MediaType.movie -> stringResource(MediaKind.Film.noun)
    card.kind == MediaKind.Music -> card.hit.year?.toString()
    else -> null
}

/** Add, on its way, or in the library. */
@Composable
private fun Corner(card: DiscoverCard, onAdd: (LibraryStatus) -> Unit, onList: () -> Unit, modifier: Modifier) {
    val colors = AaruTheme.colors
    val adding = stringResource(Design.string.adding)
    val disc = Modifier
        .size(32.dp)
        .clip(CircleShape)
        .background(colors.scrim)
    when {
        card.item != null -> Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Box(disc, contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(Design.drawable.ic_check),
                    stringResource(Design.string.in_library),
                    Modifier.size(20.dp),
                    tint = colors.onScrim
                )
            }
        }

        card.adding -> Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Box(disc, contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    Modifier
                        .size(20.dp)
                        .semantics { contentDescription = adding },
                    color = colors.onScrim,
                    strokeWidth = 2.dp
                )
            }
        }

        else -> AddTitle(card.hit.title, card.kind, onAdd, modifier, onList) {
            Box(disc, contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(Design.drawable.ic_add),
                    contentDescription = null,
                    Modifier.size(20.dp),
                    tint = colors.onScrim
                )
            }
        }
    }
}
