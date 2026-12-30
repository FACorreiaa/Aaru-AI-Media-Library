package app.aaru.shelf

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.AddTitle
import app.aaru.design.ArtChip
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.R as Design
import app.aaru.design.dayWords
import app.aaru.design.noun
import app.aaru.rules.LibraryIndex
import app.aaru.rules.MediaKind
import app.aaru.rules.Release
import app.aaru.rules.kind
import java.util.UUID

/** A title out there. [item]: the library's own, when it has the title. */
public data class CatalogCard(
    val hit: CatalogHit,
    val kind: MediaKind,
    val item: UUID?,
    val adding: Boolean,
    val release: Release? = null
) {
    public companion object {
        /** Null for a kind added after this app was built. [pending]: the writes on their way. */
        public fun of(
            hit: CatalogHit,
            library: LibraryIndex,
            pending: Set<UUID>,
            release: Release? = null
        ): CatalogCard? = hit.kind?.let { CatalogCard(hit, it, library.find(hit), hit.writing in pending, release) }
    }
}

/** What a [CatalogCard] leads to: the library's own page [onOpen] or the catalog's [onHit], the library, or a list. */
public class CatalogTaps(
    public val onOpen: (UUID) -> Unit = {},
    public val onHit: (CatalogHit) -> Unit = {},
    public val onAdd: (CatalogCard, LibraryStatus) -> Unit = { _, _ -> },
    public val onList: (CatalogHit) -> Unit = {}
)

/**
 * The poster and what it is, to be opened or added. [lines] stand under it in place of the byline.
 * Holding it offers [onWatch], where there is one.
 */
@Composable
public fun CatalogPoster(
    card: CatalogCard,
    taps: CatalogTaps,
    modifier: Modifier = Modifier,
    lines: List<String>? = null,
    onWatch: (() -> Unit)? = null
) {
    val hit = card.hit
    var offers by remember { mutableStateOf(false) }
    Box(modifier) {
        Column(
            Modifier
                .clip(MaterialTheme.shapes.medium)
                .combinedClickable(
                    onClickLabel = stringResource(R.string.library_open_title),
                    onLongClickLabel = onWatch?.let { stringResource(R.string.where_to_watch) },
                    onLongClick = onWatch?.let { { offers = true } },
                    onClick = { card.item?.let(taps.onOpen) ?: taps.onHit(hit) }
                ),
            verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
        ) {
            Box(contentAlignment = Alignment.BottomStart) {
                Poster(hit.posterUrl, card.kind, Modifier.fillMaxWidth())
                chipWords(card)?.let { ArtChip(it) }
            }
            CardName(hit.title, Modifier.padding(top = 2.dp))
            lines?.forEach { Muted(it, small = true) } ?: hit.byline?.let { Muted(it, small = true, lines = 1) }
        }
        Corner(card, { taps.onAdd(card, it) }, { taps.onList(hit) }, Modifier.align(Alignment.TopEnd))
        onWatch?.let { watch ->
            DropdownMenu(offers, { offers = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.where_to_watch)) },
                    onClick = {
                        offers = false
                        watch()
                    }
                )
            }
        }
    }
}

/** "Out now", "In 3 days", "Nov 14", "Nov 2027". */
@Composable
@ReadOnlyComposable
internal fun releaseWords(release: Release): String = when (release) {
    Release.Out -> stringResource(R.string.release_out)
    Release.Today -> stringResource(R.string.release_today)
    Release.Tomorrow -> stringResource(Design.string.airs_tomorrow)
    is Release.InDays -> pluralStringResource(Design.plurals.airs_days, release.count, release.count)
    is Release.On -> dayWords(release.date, if (release.thisYear) "MMMd" else "MMMy")
}

/** When it is out, else what tells it from the others in its row: an anime film, an album's year. */
@Composable
private fun chipWords(card: CatalogCard): String? = when {
    card.release != null -> releaseWords(card.release)
    card.kind == MediaKind.Anime && card.hit.type == MediaType.movie -> stringResource(MediaKind.Film.noun)
    card.kind == MediaKind.Music -> card.hit.year?.toString()
    else -> null
}

/** Add, on its way, or in the library. */
@Composable
private fun Corner(card: CatalogCard, onAdd: (LibraryStatus) -> Unit, onList: () -> Unit, modifier: Modifier) {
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
