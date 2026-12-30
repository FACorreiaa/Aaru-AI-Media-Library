package app.aaru.feature.firstrun

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruAlpha
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.MainButton
import app.aaru.design.Muted
import app.aaru.design.OutlineButton
import app.aaru.design.R as Design
import app.aaru.design.icon
import app.aaru.design.whole
import app.aaru.rules.Onboarding.Kind

/** The first screen: what the user keeps, any number of kinds. */
@Composable
internal fun KindsScreen(state: FirstRunState, wide: Boolean, on: FirstRunCallbacks, modifier: Modifier = Modifier) =
    FirstRunPage(
        head = PageHead(stringResource(R.string.first_kinds), stringResource(R.string.first_kinds_note), owl = true),
        ways = state.ways(on),
        columns = GridCells.Fixed(kindColumns(wide)),
        tall = true,
        modifier = modifier,
        foot = {
            OutlineButton(stringResource(R.string.first_history), { on.onBring(null) }, enabled = !state.busy)
            Muted(stringResource(R.string.first_history_from))
            MainButton(
                stringResource(R.string.first_continue),
                on.moves.onNext,
                enabled = state.kinds.isNotEmpty(),
                working = state.busy
            )
        }
    ) {
        startedImport(state.imports)?.let { whole("import") { StartedCard(it) { on.onBring(it) } } }
        items(Kind.entries, key = { it.name }) { kind ->
            KindCard(kind, kind in state.kinds) { on.onChange { it.toggled(kind) } }
        }
    }

/** A kind's name stays on one line, so with large text there are fewer beside each other. */
@Composable
private fun kindColumns(wide: Boolean): Int {
    val large = LocalDensity.current.fontScale >= LARGE
    return if (wide) {
        WIDE_COLUMNS
    } else if (large) {
        1
    } else {
        2
    }
}

@Composable
private fun KindCard(kind: Kind, chosen: Boolean, onClick: () -> Unit) {
    val colors = AaruTheme.colors
    val tint = if (chosen) colors.accent else colors.muted
    Surface(
        checked = chosen,
        onCheckedChange = { onClick() },
        modifier = Modifier.semantics { role = Role.Checkbox },
        shape = MaterialTheme.shapes.large,
        color = if (chosen) colors.accent.copy(AaruAlpha.tint).compositeOver(colors.paper) else colors.surface,
        contentColor = colors.ink,
        border = BorderStroke(if (chosen) 2.dp else 1.dp, if (chosen) colors.accent else colors.line)
    ) {
        Row(
            Modifier
                .heightIn(min = 72.dp)
                .padding(horizontal = AaruSpace.large, vertical = AaruSpace.medium),
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(kind.media.icon), contentDescription = null, tint = tint)
            Text(
                stringResource(kind.label),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            Icon(
                painterResource(if (chosen) Design.drawable.ic_check_circle else Design.drawable.ic_circle),
                contentDescription = null,
                tint = if (chosen) colors.accent else colors.lineStrong
            )
        }
    }
}

private const val WIDE_COLUMNS = 3
private const val LARGE = 1.5f
