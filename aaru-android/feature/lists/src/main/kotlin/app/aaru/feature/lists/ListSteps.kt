package app.aaru.feature.lists

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruAlpha
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.SectionTitle
import app.aaru.rules.RoadmapEntry
import app.aaru.rules.RoadmapSection

/**
 * The list by step (GRAPH-003): each title with its note, Optional, and what is read side by side. What Aaru
 * could not find stays as text in its step. The order is changed in the other view. [above] scrolls with it.
 */
@Composable
internal fun ListSteps(
    state: ListState,
    list: OpenList,
    steps: List<RoadmapSection>,
    on: RowTaps,
    above: @Composable () -> Unit
) = LazyColumn(
    Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = AaruSpace.xxlarge)
) {
    item("above") { Column { above() } }
    steps.forEachIndexed { index, step -> step(index, step, state, list, on) }
}

private fun LazyListScope.step(index: Int, step: RoadmapSection, state: ListState, list: OpenList, on: RowTaps) {
    item("step $index", contentType = "step") {
        Column(
            Modifier
                .padding(horizontal = AaruSpace.large)
                .padding(top = AaruSpace.xlarge, bottom = AaruSpace.xsmall),
            verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
        ) {
            SectionTitle(
                stringResource(R.string.list_step, index + 1, step.heading ?: stringResource(R.string.list_by_hand))
            )
            step.note?.let { Muted(it, lines = Int.MAX_VALUE) }
        }
    }
    items(step.entries, key = { it.item.title.id.toString() }, contentType = { "title" }) { entry ->
        list.byId[entry.item.title.id]?.let { member ->
            TappedRow(member, state, on, Modifier.paired(entry.pair != null)) {
                EntryNotes(entry, startsHere = list.startsAt == member.id)
            }
        }
    }
    if (step.missing.isNotEmpty()) item("missing $index", contentType = "missing") { Missing(step.missing) }
}

/** A bar down the side joins the titles read side by side. */
@Composable
private fun Modifier.paired(pair: Boolean): Modifier {
    val color = AaruTheme.colors.accent
    return if (pair) drawBehind { drawRect(color, size = Size(3.dp.toPx(), size.height)) } else this
}

@Composable
private fun EntryNotes(entry: RoadmapEntry, startsHere: Boolean) {
    entry.note?.let { Muted(it, lines = Int.MAX_VALUE) }
    if (!startsHere && !entry.optional && !entry.startsPair) return
    FlowRow(
        Modifier.padding(top = AaruSpace.xsmall),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.xsmall),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
    ) {
        if (startsHere) Tag(stringResource(R.string.list_start_here), strong = true)
        if (entry.optional) Tag(stringResource(R.string.list_optional))
        if (entry.startsPair) Tag(stringResource(R.string.list_side_by_side))
    }
}

@Composable
private fun Tag(text: String, strong: Boolean = false) {
    val colors = AaruTheme.colors
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (strong) colors.ink else colors.ink.copy(alpha = AaruAlpha.tint))
            .padding(horizontal = AaruSpace.small, vertical = 2.dp)
    ) {
        Text(
            text,
            color = if (strong) colors.paper else colors.ink,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun Missing(names: List<String>) = Column(
    Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.small),
    verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
) {
    Muted(stringResource(R.string.list_missing))
    names.forEach { Muted(stringResource(R.string.list_missing_one, it), lines = Int.MAX_VALUE) }
}
