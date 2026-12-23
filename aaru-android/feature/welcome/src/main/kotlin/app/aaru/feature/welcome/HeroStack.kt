package app.aaru.feature.welcome

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaru.design.OWL_ASPECT
import kotlin.math.roundToInt

/**
 * The owl over the copy on a phone, as the iPhone's `HeroStack`. The copy takes the larger type when
 * that fits in [available] under the smallest owl; the owl then takes the height left over, up to its
 * full size. When even the smallest of both run past [available], the stack is taller and the page scrolls.
 */
@Composable
internal fun HeroStack(
    available: Dp,
    spacing: Dp,
    owl: @Composable () -> Unit,
    copy: @Composable (CopySize) -> Unit,
    modifier: Modifier = Modifier
) {
    SubcomposeLayout(modifier) { constraints ->
        val gap = spacing.roundToPx()
        val room = available.roundToPx() - gap
        val smallest = SmallestOwl.roundToPx()
        val loose = Constraints(maxWidth = constraints.maxWidth)

        fun measured(size: CopySize) = subcompose(size) { copy(size) }.single().measure(loose)
        val text = measured(CopySize.Regular).takeIf { it.height <= room - smallest } ?: measured(CopySize.Compact)

        val height = (room - text.height).coerceIn(smallest, LargestOwl.roundToPx())
        val picture = subcompose("owl", owl)
            .single()
            .measure(Constraints.fixed((height * OWL_ASPECT).roundToInt(), height))
        layout(constraints.maxWidth, height + gap + text.height) {
            picture.placeRelative((constraints.maxWidth - picture.width) / 2, 0)
            text.placeRelative((constraints.maxWidth - text.width) / 2, height + gap)
        }
    }
}

private val SmallestOwl = 88.dp
private val LargestOwl = 195.dp
