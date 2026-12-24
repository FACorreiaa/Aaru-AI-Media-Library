package app.aaru.shelf

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.design.AaruSpace
import app.aaru.design.BETWEEN
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.label
import app.aaru.design.noun
import app.aaru.design.positionWords
import app.aaru.rules.MediaKind
import app.aaru.rules.position

/** A library item with a kind this version knows. */
public data class ShelfTitle(val entry: LibraryEntry, val kind: MediaKind)

/** The same title as a row. With no [taps] it is only shown. */
@Composable
public fun TitleRow(title: ShelfTitle, taps: TitleTaps?, modifier: Modifier = Modifier) {
    val (entry, kind) = title
    Row(
        modifier
            .fillMaxWidth()
            .then(if (taps == null) Modifier else Modifier.opens(entry, taps))
            .padding(vertical = AaruSpace.small),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Poster(entry.title.posterUrl, kind, Modifier.width(48.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)) {
            Text(
                entry.title.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Muted(metaWords(title))
            Muted(
                listOfNotNull(
                    stringResource(entry.status.label(kind)),
                    entry.position?.let { positionWords(it) }
                ).joinToString(BETWEEN)
            )
        }
    }
}

/** "1997 · Film", or "Radiohead · 1997" for an album. */
@Composable
@ReadOnlyComposable
public fun metaWords(title: ShelfTitle): String {
    val about = title.entry.title
    val year = about.year?.toString()
    val parts = if (title.kind == MediaKind.Music) {
        listOf(about.byline, year)
    } else {
        listOf(year, stringResource(title.kind.noun))
    }
    return parts.filterNotNull().joinToString(BETWEEN)
}

/** A tap opens the title's page. A long press, where there is [onMore], shows what can be done with it from here. */
public class TitleTaps(public val onOpen: (LibraryEntry) -> Unit, public val onMore: ((LibraryEntry) -> Unit)? = null)

@OptIn(ExperimentalFoundationApi::class)
@Composable
public fun Modifier.opens(entry: LibraryEntry, taps: TitleTaps, shape: Shape = MaterialTheme.shapes.medium): Modifier {
    val more = taps.onMore
    return clip(shape).combinedClickable(
        onClickLabel = stringResource(R.string.library_open_title),
        onLongClickLabel = more?.let { stringResource(R.string.library_open_actions) },
        onLongClick = more?.let { { it(entry) } },
        onClick = { taps.onOpen(entry) }
    )
}
