package app.aaru.feature.title

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.Relation
import app.aaru.api.generated.models.RelationNode
import app.aaru.design.AaruSpace
import app.aaru.design.BETWEEN
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.Tag
import app.aaru.design.label
import app.aaru.rules.kind
import app.aaru.rules.year
import app.aaru.shelf.CardName
import app.aaru.shelf.R as Shelf

/** A related title: its poster, its name, what tells it from others of that name, and where the user is with it. [poster] marks that. */
@Composable
internal fun RelatedCard(
    node: RelationNode,
    startsHere: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    poster: Modifier = Modifier
) {
    val kind = node.kind ?: return
    Column(
        modifier
            .width(relatedCardWidth())
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClickLabel = stringResource(Shelf.string.library_open_title), onClick = onOpen),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
    ) {
        Box {
            Poster(node.posterUrl, kind, poster.fillMaxWidth())
            if (startsHere) {
                Tag(
                    stringResource(R.string.related_start),
                    Modifier.padding(AaruSpace.xsmall),
                    strong = true
                )
            }
        }
        CardName(node.ref.title.orEmpty(), lines = if (LocalDensity.current.fontScale > LARGE_TEXT) LARGE_LINES else 2)
        listOfNotNull(node.year, formatWords(node.format))
            .takeIf { it.isNotEmpty() }
            ?.let { Muted(it.joinToString(BETWEEN), small = true) }
        node.status?.let { Tag(stringResource(it.label(kind))) }
    }
}

/** As wide for every kind, so the columns of a graph line up. It grows with the text, as far as a phone has room. */
@Composable
internal fun relatedCardWidth(): Dp = CARD * LocalDensity.current.fontScale.coerceIn(1f, LARGE_TEXT)

/** The source's own word for what it is, in the reader's. Null for one this app does not know. */
@Composable
private fun formatWords(format: String?): String? = when (format) {
    "tv" -> R.string.format_tv
    "tv_short" -> R.string.format_tv_short
    "movie" -> R.string.format_film
    "ova" -> R.string.format_ova
    "ona" -> R.string.format_ona
    "special" -> R.string.format_special
    "manga" -> R.string.format_manga
    "novel" -> R.string.format_novel
    "one_shot" -> R.string.format_one_shot
    else -> null
}?.let { stringResource(it) }

/** What a line in the graph says, or null for a step along the main chain. */
@Composable
internal fun lineWords(relation: Relation): String? = when (relation) {
    Relation.sequel, Relation.prequel -> null
    Relation.adaptation -> R.string.line_adapted
    Relation.source -> R.string.line_source
    Relation.sideStory -> R.string.line_side_story
    Relation.parent -> R.string.line_main_story
    Relation.spinOff -> R.string.line_spin_off
    Relation.alternative -> R.string.line_other_version
    Relation.summary -> R.string.line_recap
    Relation.other, Relation.unknown -> R.string.line_related
}?.let { stringResource(it) }

private val CARD = 96.dp
private const val LARGE_TEXT = 1.5f
private const val LARGE_LINES = 4
