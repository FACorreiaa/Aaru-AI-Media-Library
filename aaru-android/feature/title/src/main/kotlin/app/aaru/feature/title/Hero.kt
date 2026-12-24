package app.aaru.feature.title

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.TitleDetail
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.BETWEEN
import app.aaru.design.Backdrop
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.R as Design
import app.aaru.design.noun
import app.aaru.design.positionWords
import app.aaru.rules.MediaKind
import app.aaru.rules.position

/** The backdrop, the poster standing over its lower edge, the name, and how far along it is. */
@Composable
internal fun TitleHero(room: TitleContent.Room, wide: Boolean, modifier: Modifier = Modifier) {
    val about = room.entry.title
    val tall = if (wide) 300.dp else 200.dp
    val overlap = if (wide) 64.dp else 48.dp
    val art = about.backdropUrl
    Box(modifier.fillMaxWidth()) {
        if (art != null) {
            Box(
                Modifier
                    .height(tall)
                    .clip(MaterialTheme.shapes.extraLarge)
            ) {
                Backdrop(art, Modifier.height(tall))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(tall)
                        .background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to AaruTheme.colors.paper))
                )
            }
        }
        Row(
            Modifier.padding(top = if (art == null) 0.dp else tall - overlap),
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.large)
        ) {
            Poster(
                about.posterUrl,
                room.kind,
                Modifier
                    .width(if (wide) 140.dp else 96.dp)
                    .border(1.dp, AaruTheme.colors.line, MaterialTheme.shapes.medium)
            )
            Column(
                Modifier.padding(top = if (art == null) 0.dp else overlap + AaruSpace.small),
                verticalArrangement = Arrangement.spacedBy(AaruSpace.small)
            ) {
                Name(about.title)
                Muted(metaWords(about.year, room.kind, room.title), lines = 4)
                if (room.isRead) about.byline?.let { Muted(it) }
                HowFar(room)
            }
        }
    }
}

@Composable
internal fun Name(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) {
    Text(
        text,
        modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.SemiBold,
        textAlign = align
    )
}

/** The bar says what the words do, so it is only drawn. */
@Composable
private fun HowFar(room: TitleContent.Room) {
    val position = room.entry.position ?: return
    Muted(positionWords(position))
    position.done?.let { done ->
        LinearProgressIndicator(
            progress = { done },
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 320.dp)
                .clearAndSetSemantics { },
            color = AaruTheme.colors.accent,
            trackColor = AaruTheme.colors.lineStrong,
            drawStopIndicator = { }
        )
    }
}

/** "2022 · Show · 48 min · Returning series". */
@Composable
internal fun metaWords(year: Int?, kind: MediaKind, title: TitleDetail?): String = listOfNotNull(
    year?.toString(),
    stringResource(kind.noun),
    title?.runtimeMinutes?.let { stringResource(R.string.title_minutes, it) },
    title?.status?.label?.let { stringResource(it) }
).joinToString(BETWEEN)

/** Null for a status added later. */
@get:StringRes
private val TitleDetail.Status.label: Int?
    get() = when (this) {
        TitleDetail.Status.upcoming -> Design.string.show_upcoming
        TitleDetail.Status.returning -> Design.string.show_returning
        TitleDetail.Status.ended -> Design.string.show_ended
        TitleDetail.Status.canceled -> Design.string.show_canceled
        TitleDetail.Status.unknown -> null
    }

internal class Album(
    val name: String,
    val posterUrl: String?,
    val artist: String?,
    val year: Int?,
    val genres: List<String>
)

/** An album leads with its square cover, the artist under the name, and its genres (MUS-001). */
@Composable
internal fun AlbumHeader(about: Album, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
    ) {
        Poster(
            about.posterUrl,
            MediaKind.Music,
            Modifier
                .widthIn(max = 280.dp)
                .padding(bottom = AaruSpace.medium)
        )
        Name(about.name, align = TextAlign.Center)
        about.artist?.let {
            Text(
                it,
                color = AaruTheme.colors.muted,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
        }
        about.year?.let { Muted(it.toString()) }
        if (about.genres.isNotEmpty()) Genres(about.genres)
    }
}

@Composable
private fun Genres(genres: List<String>) {
    val spoken = stringResource(R.string.title_genres, genres.joinToString())
    FlowRow(
        Modifier
            .padding(top = AaruSpace.small)
            .clearAndSetSemantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.small, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.small)
    ) {
        genres.forEach { genre ->
            Text(
                genre.replaceFirstChar(Char::titlecase),
                Modifier
                    .background(AaruTheme.colors.surface, CircleShape)
                    .padding(horizontal = AaruSpace.medium, vertical = AaruSpace.xsmall),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}
