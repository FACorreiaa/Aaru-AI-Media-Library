package app.aaru.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.design.AaruSpace
import app.aaru.rules.NowItem
import app.aaru.rules.NowTitles

/** One group's newest few, in a strip on a phone and a grid on anything wider. */
@Composable
internal fun NowSection(
    titles: NowTitles,
    state: LibraryState,
    on: LibraryCallbacks,
    onOpen: (LibraryEntry) -> Unit,
    wide: Dp
) {
    val shown = titles.active.take(MOST_SHOWN)
    val open = { backlog: Boolean -> on.onGroup(titles.group, state.filter.kind, backlog) }
    val card = @Composable { item: NowItem, size: Modifier ->
        NowCard(
            item,
            pending = item.entry.id in state.pending,
            onOpen = { onOpen(item.entry) },
            onStep = { on.titles.onStep(item, it) },
            modifier = size
        )
    }
    Column(
        Modifier.padding(top = AaruSpace.small, bottom = AaruSpace.medium),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.small)
    ) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            SectionTitle(stringResource(titles.group.label))
            if (titles.active.size > MOST_SHOWN) {
                TextButton({ open(false) }) { Text(stringResource(R.string.now_show_all, titles.active.size)) }
            }
        }
        if (wide < WIDE) {
            val width = if (LocalDensity.current.fontScale > LARGE_TEXT) wide - 48.dp else minOf(CARD, wide - 48.dp)
            LazyRow(
                Modifier.requiredWidth(wide),
                contentPadding = PaddingValues(horizontal = AaruSpace.large),
                horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)
            ) {
                items(shown, key = { it.entry.id.toString() }) { card(it, Modifier.width(width)) }
            }
        } else {
            val columns = (wide / WIDE_CARD).toInt().coerceIn(2, MOST_COLUMNS)
            shown.chunked(columns).forEach { row ->
                Row(
                    Modifier.padding(bottom = AaruSpace.small),
                    horizontalArrangement = Arrangement.spacedBy(AaruSpace.large)
                ) {
                    row.forEach { card(it, Modifier.weight(1f)) }
                    repeat(columns - row.size) { Column(Modifier.weight(1f)) { } }
                }
            }
        }
        if (titles.backlog.isNotEmpty()) {
            val count = titles.backlog.size
            TextButton({ open(true) }) { Text(pluralStringResource(R.plurals.now_backlog, count, count)) }
        }
    }
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold
    )
}

private const val MOST_SHOWN = 6
private const val MOST_COLUMNS = 3
private const val LARGE_TEXT = 1.5f
private val CARD = 300.dp
private val WIDE_CARD = 340.dp
private val WIDE = 720.dp
