package app.aaru.feature.discover

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme

/** The views of one page, under its bar. [label] says what the choice is of. */
@Composable
internal fun <T> Segments(views: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, label: String) {
    BoxWithConstraints(Modifier.fillMaxWidth(), Alignment.Center) {
        val row = (maxWidth - AaruSpace.large * 2).coerceAtMost(WIDEST)
        val size = fitting(views.map { it.second }, row / views.size - BESIDE_A_NAME)
        SingleChoiceSegmentedButtonRow(
            Modifier
                .padding(horizontal = AaruSpace.large, vertical = AaruSpace.xsmall)
                .widthIn(max = WIDEST)
                .fillMaxWidth()
                .semantics { contentDescription = label }
        ) {
            views.forEachIndexed { index, (view, name) ->
                SegmentedButton(
                    selected = view == selected,
                    onClick = { onSelect(view) },
                    shape = SegmentedButtonDefaults.itemShape(index, views.size),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = AaruTheme.colors.ink,
                        activeContentColor = AaruTheme.colors.paper,
                        activeBorderColor = AaruTheme.colors.ink,
                        inactiveBorderColor = AaruTheme.colors.lineStrong
                    ),
                    icon = {}
                ) { Text(name, fontSize = size, maxLines = 1) }
            }
        }
    }
}

/** The size at which the longest of [names] fits [room]: a button's own, or smaller where large text would be cut. */
@Composable
private fun fitting(names: List<String>, room: Dp): TextUnit {
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val longest = names.maxOf { measurer.measure(it, style, maxLines = 1).size.width }
    return with(LocalDensity.current) {
        // In pixels, because large text does not grow by the same factor at every size.
        val fits = (room.toPx() / longest).coerceAtMost(1f)
        if (fits < 1f) (style.fontSize.toPx() * fits).toSp() else style.fontSize
    }
}

private val WIDEST = 420.dp

/** What a segment keeps free: its own padding, and its outline. */
private val BESIDE_A_NAME = 28.dp
