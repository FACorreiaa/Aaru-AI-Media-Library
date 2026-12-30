package app.aaru.feature.firstrun

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.ArtChip
import app.aaru.design.BETWEEN
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.R as Design
import app.aaru.design.SectionTitle
import app.aaru.design.label
import app.aaru.rules.MediaKind
import app.aaru.rules.Onboarding
import app.aaru.rules.Onboarding.Kind
import app.aaru.rules.key

/** A title to pick. Its status shows on the art; a saved one, or one in the library already, has a check and stays. */
@Composable
internal fun PickPoster(hit: CatalogHit, kind: Kind, look: Look, taps: PosterTaps, modifier: Modifier = Modifier) {
    var chooses by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val fixed = look is Look.Saved || look == Look.InLibrary
    val status = look.status
    val name = listOfNotNull(hit.title, hit.year?.toString()).joinToString(", ")
    val state = stateWords(look, kind.media)
    val tap = tapWords(status, kind, taps.offers)
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                enabled = !fixed,
                role = Role.Button,
                onClickLabel = tap,
                onLongClickLabel = stringResource(R.string.first_choose),
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    chooses = true
                },
                onClick = taps.onTap
            ).semantics(mergeDescendants = true) {
                contentDescription = name
                stateDescription = state
                selected = status != null
            },
        verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
    ) {
        Box {
            Poster(
                hit.posterUrl,
                kind.media,
                Modifier
                    .fillMaxWidth()
                    .chosen(status != null, AaruTheme.colors.accent)
            )
            if (fixed) Check(Modifier.align(Alignment.TopEnd))
            status?.let {
                ArtChip(stringResource(it.label(kind.media)), Modifier.align(Alignment.BottomStart), strong = true)
            }
            Statuses(chooses, status, kind.media, taps) { chooses = false }
        }
        Column(Modifier.clearAndSetSemantics { }) {
            PosterName(hit.title)
            detail(hit, kind)?.let { Muted(it, small = true, lines = 1) }
        }
    }
}

@Composable
private fun Statuses(open: Boolean, status: LibraryStatus?, kind: MediaKind, taps: PosterTaps, onClose: () -> Unit) =
    DropdownMenu(open, onClose) {
        val choose = { chosen: LibraryStatus? ->
            onClose()
            taps.onStatus(chosen)
        }
        taps.offers.forEach { offered ->
            DropdownMenuItem(
                text = { Text(stringResource(offered.label(kind))) },
                onClick = { choose(offered) },
                trailingIcon = if (offered == status) {
                    { Icon(painterResource(Design.drawable.ic_check), contentDescription = null) }
                } else {
                    null
                }
            )
        }
        if (status != null) {
            HorizontalDivider(color = AaruTheme.colors.line)
            DropdownMenuItem(
                text = { Text(stringResource(R.string.first_remove), color = AaruTheme.colors.danger) },
                onClick = { choose(null) }
            )
        }
    }

@Composable
private fun Check(modifier: Modifier) = Box(
    modifier
        .padding(AaruSpace.small)
        .size(26.dp)
        .background(AaruTheme.colors.accent, CircleShape),
    contentAlignment = Alignment.Center
) {
    Icon(
        painterResource(Design.drawable.ic_check),
        contentDescription = null,
        Modifier.size(18.dp),
        tint = AaruTheme.colors.onAccent
    )
}

@Composable
internal fun PosterName(title: String) = Text(
    title,
    style = MaterialTheme.typography.bodyMedium,
    fontWeight = FontWeight.SemiBold,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis
)

@Composable
internal fun Modifier.chosen(chosen: Boolean, color: Color): Modifier =
    if (chosen) border(3.dp, color, MaterialTheme.shapes.medium) else this

private val Look.status: LibraryStatus?
    get() = when (this) {
        is Look.Picked -> status
        is Look.Saved -> status
        Look.Open, Look.InLibrary -> null
    }

@Composable
private fun stateWords(look: Look, kind: MediaKind): String = when (look) {
    Look.Open -> ""
    is Look.Picked -> stringResource(look.status.label(kind))
    is Look.Saved -> stringResource(R.string.first_saved, stringResource(look.status.label(kind)))
    Look.InLibrary -> stringResource(Design.string.in_library)
}

/** What a tap will do. Where one status is all there is, it goes on and off. */
@Composable
private fun tapWords(status: LibraryStatus?, kind: Kind, offers: List<LibraryStatus>): String {
    val next = offers.singleOrNull().let { only ->
        if (only == null) Onboarding.nextStatus(status, kind) else only.takeIf { status == null }
    }
    return next?.let { stringResource(R.string.first_mark, stringResource(it.label(kind.media))) }
        ?: stringResource(R.string.first_take_off)
}

/** The year; an album leads with its artist, a book and a manga add who wrote it. */
private fun detail(hit: CatalogHit, kind: Kind): String? {
    val year = hit.year?.toString()
    val parts = when (kind) {
        Kind.Album -> listOf(hit.byline, year)
        Kind.Book, Kind.Manga -> listOf(year, hit.byline)
        Kind.Film, Kind.Show, Kind.Anime -> listOf(year)
    }
    return parts.filterNotNull().joinToString(BETWEEN).ifEmpty { null }
}

/** A heading over a strip of posters that runs to the window's edges. */
@Composable
internal fun PosterRow(
    title: String,
    hits: List<CatalogHit>,
    modifier: Modifier = Modifier,
    note: String? = null,
    poster: @Composable (CatalogHit) -> Unit
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
    SectionTitle(title, Modifier.padding(horizontal = AaruSpace.large))
    note?.let { Muted(it, Modifier.padding(horizontal = AaruSpace.large)) }
    LazyRow(
        contentPadding = PaddingValues(horizontal = AaruSpace.large),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)
    ) {
        items(hits.distinctBy { it.key }, key = { it.key }) { poster(it) }
    }
}
