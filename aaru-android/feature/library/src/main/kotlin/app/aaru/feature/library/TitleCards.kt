package app.aaru.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.label
import app.aaru.design.positionWords
import app.aaru.rules.MediaKind
import app.aaru.rules.position
import app.aaru.shelf.ShelfTitle
import app.aaru.shelf.TitleTaps
import app.aaru.shelf.opens

/** The grid's card: the poster, the title, and how far along it is, else its status. */
@Composable
internal fun PosterCard(title: ShelfTitle, taps: TitleTaps, modifier: Modifier = Modifier) {
    val (entry, kind) = title
    Column(
        modifier
            .fillMaxWidth()
            .opens(entry, taps),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
    ) {
        Poster(entry.title.posterUrl, kind, Modifier.fillMaxWidth())
        Text(
            entry.title.title,
            Modifier.padding(top = 2.dp),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (kind == MediaKind.Music) entry.title.byline?.let { Muted(it, small = true) }
        Muted(
            entry.position?.let { positionWords(it) } ?: stringResource(entry.status.label(kind)),
            small = true
        )
    }
}
