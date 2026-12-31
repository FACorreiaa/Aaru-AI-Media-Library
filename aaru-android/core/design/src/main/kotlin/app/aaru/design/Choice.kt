package app.aaru.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One of a [ChoiceStrip]'s choices, with a count when it has one. */
public data class Choice<T>(val value: T, val label: String, val count: Int? = null)

/**
 * One choice of several, in a strip that scrolls sideways and brings the chosen one into view. [inset] is what
 * it keeps free before the first, for a page without a margin of its own.
 */
@Composable
public fun <T> ChoiceStrip(
    choices: List<Choice<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    inset: Dp = AaruSpace.large
) {
    val chosen = choices.indexOfFirst { it.value == selected }.coerceAtLeast(0)
    val scroll = rememberLazyListState(chosen)
    LaunchedEffect(chosen) {
        val shown = scroll.layoutInfo.visibleItemsInfo.find { it.index == chosen }
        val inside = shown != null &&
            shown.offset >= 0 &&
            shown.offset + shown.size <= scroll.layoutInfo.viewportEndOffset
        if (!inside) scroll.animateScrollToItem(chosen)
    }
    LazyRow(
        modifier
            .selectableGroup()
            .semantics { contentDescription = label },
        state = scroll,
        contentPadding = PaddingValues(horizontal = inset),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.small)
    ) {
        items(choices) { choice -> ChoiceChip(choice, choice.value == selected) { onSelect(choice.value) } }
    }
}

@Composable
private fun <T> ChoiceChip(choice: Choice<T>, selected: Boolean, onClick: () -> Unit) {
    val colors = AaruTheme.colors
    val count = choice.count?.let { numeral(it) }
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(choice.label, maxLines = 1) },
        trailingIcon = count?.let {
            { Text(it, color = if (selected) colors.paper else colors.muted, maxLines = 1) }
        },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color.Transparent,
            labelColor = colors.ink,
            selectedContainerColor = colors.ink,
            selectedLabelColor = colors.paper
        ),
        border = if (selected) null else BorderStroke(1.dp, colors.lineStrong)
    )
}
