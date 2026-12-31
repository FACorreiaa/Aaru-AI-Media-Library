package app.aaru.feature.discover

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.Listen
import app.aaru.api.generated.models.ListenTopItemsInner
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.BETWEEN
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.clockWords
import app.aaru.design.numeral
import app.aaru.rules.ListenRank
import app.aaru.rules.MediaKind
import app.aaru.rules.by
import app.aaru.rules.name
import app.aaru.rules.source
import java.time.ZoneId

/** One track at the time it was played. [onOpen] opens its album, and is null while the library has none. */
@Composable
internal fun ListenRow(listen: Listen, zone: ZoneId, onOpen: (() -> Unit)?) = Played(
    listen.track,
    listOfNotNull(listen.artist, listen.source).joinToString(BETWEEN),
    clockWords(listen.listenedAt, zone),
    listen.coverUrl,
    onOpen
)

/** One of a top list, at its [place]. */
@Composable
internal fun TopRow(place: Int, row: ListenTopItemsInner, rank: ListenRank, onOpen: (() -> Unit)?) = Played(
    row.name(rank),
    row.by(rank),
    pluralStringResource(R.plurals.listens_plays, row.count, numeral(row.count)),
    row.coverUrl,
    onOpen
) {
    Text(
        numeral(place),
        Modifier.widthIn(min = 28.dp),
        color = AaruTheme.colors.muted,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1
    )
}

/** [figure] stands at the end of the row, and under the words where large text leaves no room beside them. */
@Composable
private fun Played(
    name: String,
    about: String?,
    figure: String,
    cover: String?,
    onOpen: (() -> Unit)?,
    before: @Composable () -> Unit = {}
) {
    val large = LocalDensity.current.fontScale > LARGE_TEXT
    val opens = stringResource(R.string.listens_open)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(
                if (onOpen == null) {
                    Modifier.semantics(mergeDescendants = true) { }
                } else {
                    Modifier.clickable(onClickLabel = opens, role = Role.Button, onClick = onOpen)
                }
            ),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        before()
        Poster(cover, MediaKind.Music, Modifier.width(40.dp), MaterialTheme.shapes.small)
        Column(Modifier.weight(1f)) {
            Text(
                name,
                fontWeight = FontWeight.Medium,
                maxLines = if (large) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
            about?.let { Muted(it, lines = if (large) 2 else 1) }
            if (large) Muted(figure, lines = 1)
        }
        if (!large) Muted(figure, lines = 1)
    }
}

private const val LARGE_TEXT = 1.3f
