package app.aaru.feature.title

import android.icu.text.ListFormatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.WorldLaneKind
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.label
import app.aaru.rules.kind
import app.aaru.rules.worldShare

/** "5 of 11". */
@Composable
@ReadOnlyComposable
internal fun worldCount(finished: Int, total: Int): String = stringResource(R.string.world_count, finished, total)

/** "Books, Films, and Shows". */
@Composable
@ReadOnlyComposable
private fun kindNames(kinds: List<WorldLaneKind>): String {
    val names = mutableListOf<String>()
    for (lane in kinds) lane.kind?.let { names += stringResource(it.label) }
    return ListFormatter.getInstance(LocalLocale.current.platformLocale).format(names)
}

/** How far through a World the user is: the count, its kinds, and a bar that says the same. */
@Composable
internal fun WorldProgress(finished: Int, total: Int, kinds: List<WorldLaneKind>, modifier: Modifier = Modifier) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                worldCount(finished, total),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            Muted(kindNames(kinds))
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(AaruTheme.colors.line)
        ) {
            Box(
                Modifier
                    .fillMaxWidth(worldShare(finished, total))
                    .fillMaxHeight()
                    .background(AaruTheme.colors.accent, CircleShape)
            )
        }
    }

/** What the map's marks mean. */
@Composable
internal fun WorldLegend(modifier: Modifier = Modifier) = FlowRow(
    modifier.semantics(mergeDescendants = true) { },
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.large),
    verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
) {
    val colors = AaruTheme.colors
    Meaning(stringResource(Design.string.status_finished)) { FinishedMark() }
    Meaning(stringResource(R.string.related_start)) {
        Box(Modifier.size(MARK).border(2.dp, colors.accent, MaterialTheme.shapes.extraSmall))
    }
    Meaning(stringResource(R.string.world_ahead)) {
        Box(Modifier.size(MARK).border(1.dp, colors.lineStrong, MaterialTheme.shapes.extraSmall))
    }
}

@Composable
private fun Meaning(text: String, mark: @Composable () -> Unit) = Row(
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.xsmall),
    verticalAlignment = Alignment.CenterVertically
) {
    mark()
    Muted(text, small = true)
}

/** The tick of a finished title, readable over any poster. */
@Composable
internal fun FinishedMark(modifier: Modifier = Modifier) = Icon(
    painterResource(Design.drawable.ic_check_circle),
    contentDescription = null,
    modifier
        .background(AaruTheme.colors.paper, CircleShape)
        .size(MARK),
    tint = AaruTheme.colors.accent
)

private val MARK = 18.dp
