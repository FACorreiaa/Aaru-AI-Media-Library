package app.aaru.feature.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.ChatRoadmap
import app.aaru.api.generated.models.ChatRoadmapItem
import app.aaru.api.generated.models.ChatRoadmapStep
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.CompactButton
import app.aaru.design.Muted
import app.aaru.design.Tag
import app.aaru.design.card
import app.aaru.design.noun
import app.aaru.rules.kind
import app.aaru.rules.stages
import app.aaru.rules.startsPair
import app.aaru.rules.titles

/**
 * The list Aaru planned (ASK-011): its name and steps, each title as Aaru named it. Its one button leads to the
 * import's review, where titles are matched and added. [onReview] is null when that import was deleted.
 */
@Composable
internal fun RoadmapCard(roadmap: ChatRoadmap, onReview: (() -> Unit)?) = Column(
    Modifier
        .fillMaxWidth()
        .card()
        .padding(AaruSpace.large),
    verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)
) {
    Column {
        roadmap.listName?.let {
            Text(
                it,
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
        Muted(stringResource(R.string.roadmap_note, countWords(roadmap)), lines = Int.MAX_VALUE)
    }
    roadmap.steps.forEachIndexed { index, step -> Step(step, index + 1) }
    if (onReview != null) {
        CompactButton(onReview) { Text(stringResource(R.string.roadmap_review)) }
    } else {
        Muted(stringResource(R.string.roadmap_review_gone), lines = Int.MAX_VALUE)
    }
}

@Composable
private fun countWords(roadmap: ChatRoadmap): String {
    val titles = pluralStringResource(R.plurals.roadmap_titles, roadmap.titles, roadmap.titles)
    val stages = roadmap.stages
    return if (stages == 0) titles else pluralStringResource(R.plurals.roadmap_stages, stages, titles, stages)
}

@Composable
private fun Step(step: ChatRoadmapStep, number: Int) = Column(
    Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(AaruSpace.small)
) {
    step.heading?.let {
        Text(
            stringResource(R.string.roadmap_step, number, it),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
    step.note?.let { Muted(it, lines = Int.MAX_VALUE) }
    step.items.forEachIndexed { index, item -> Item(item, step.items.startsPair(index)) }
}

@Composable
private fun Item(item: ChatRoadmapItem, startsPair: Boolean) = Column(
    Modifier
        .fillMaxWidth()
        .then(if (item.pair == null) Modifier else Modifier.besideLine())
        .semantics(mergeDescendants = true) { }
) {
    Text(item.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        // "Film · 2022", "Book · Jonathan Hickman": what tells it from another of its name.
        val facts = listOfNotNull(item.kind?.let { stringResource(it.noun) }, item.author, item.year?.toString())
        Muted(facts.joinToString(" · "))
        if (item.optional == true) Tag(stringResource(R.string.roadmap_optional))
        if (startsPair) Tag(stringResource(R.string.roadmap_side_by_side))
    }
    item.note?.let { Muted(it, lines = Int.MAX_VALUE) }
}

/** The line down the two that are read side by side. */
@Composable
private fun Modifier.besideLine(): Modifier {
    val color = AaruTheme.colors.accent
    return drawBehind {
        val x = if (layoutDirection == LayoutDirection.Ltr) 1.dp.toPx() else size.width - 1.dp.toPx()
        drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
    }.padding(start = AaruSpace.medium)
}
