package app.aaru.feature.firstrun

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Owl
import app.aaru.design.R as Design
import app.aaru.design.whole

/** What every screen of the flow says at its top. */
internal class PageHead(val title: String, val note: String? = null, val owl: Boolean = false)

/** The ways off a screen that all have. [onBack] is null on the first. While [busy] neither is taken. */
internal class PageWays(val onSkip: () -> Unit = {}, val onBack: (() -> Unit)? = null, val busy: Boolean = false)

/**
 * One screen of the flow (DESIGN.md §0a): Back and Skip, a headline, the screen's own [content] under it, and
 * its [foot] pinned below. A [tall] foot follows the content instead where it would take most of the window.
 * With [bleeds] the content runs from edge to edge and keeps its own margin.
 */
@Composable
internal fun FirstRunPage(
    head: PageHead,
    ways: PageWays,
    foot: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    columns: GridCells = GridCells.Fixed(1),
    tall: Boolean = false,
    bleeds: Boolean = false,
    content: LazyGridScope.() -> Unit
) {
    Surface(modifier.fillMaxSize(), color = AaruTheme.colors.paper, contentColor = AaruTheme.colors.ink) {
        BoxWithConstraints(Modifier.safeDrawingPadding()) {
            val roomy = maxHeight >= ROOMY && LocalDensity.current.fontScale < LARGE_TEXT
            val pinned = roomy || !tall
            val margin = if (bleeds) 0.dp else AaruSpace.large
            Column {
                Ways(ways)
                LazyVerticalGrid(
                    columns,
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(start = margin, end = margin, bottom = AaruSpace.xxlarge),
                    verticalArrangement = Arrangement.spacedBy(AaruSpace.large),
                    horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)
                ) {
                    whole("head") { Head(head, Modifier.padding(horizontal = AaruSpace.large - margin)) }
                    content()
                    if (!pinned) whole("foot") { Foot(foot) }
                }
                if (pinned) Foot(foot, Modifier.padding(horizontal = AaruSpace.large))
            }
        }
    }
}

@Composable
private fun Ways(ways: PageWays) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = AaruSpace.xsmall),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ways.onBack?.let {
            IconButton(it, enabled = !ways.busy) {
                Icon(painterResource(Design.drawable.ic_back), stringResource(Design.string.back))
            }
        }
        Spacer(Modifier.weight(1f))
        SkipButton(ways.onSkip, enabled = !ways.busy)
    }
}

@Composable
internal fun SkipButton(onSkip: () -> Unit, enabled: Boolean) {
    val hint = stringResource(R.string.first_skip_hint)
    TextButton(onSkip, Modifier.semantics { onClick(hint, action = null) }, enabled = enabled) {
        Text(stringResource(R.string.first_skip), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Head(head: PageHead, modifier: Modifier) =
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
        if (head.owl) {
            Owl(
                Modifier
                    .height(132.dp)
                    .clearAndSetSemantics { }
            )
        }
        Text(
            head.title,
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold
        )
        head.note?.let { Text(it, color = AaruTheme.colors.muted, style = MaterialTheme.typography.bodyLarge) }
    }

@Composable
internal fun Foot(foot: @Composable ColumnScope.() -> Unit, modifier: Modifier = Modifier) =
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 520.dp)
                .padding(vertical = AaruSpace.medium),
            verticalArrangement = Arrangement.spacedBy(AaruSpace.medium),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = foot
        )
    }

/** Said as it comes, over the button that tries again. */
@Composable
internal fun ProblemLine(problem: Problem?) {
    if (problem != null) {
        Text(
            problemWords(problem),
            Modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
            color = AaruTheme.colors.danger,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

/** What the button of a screen says: [words], unless the last try failed. */
@Composable
internal fun buttonWords(problem: Problem?, words: String): String = when (problem) {
    null, Problem.Full, is Problem.NotFound -> words

    is Problem.PicksNotSaved, is Problem.FavoritesNotSaved, is Problem.AnswerNotSaved ->
        stringResource(Design.string.try_again)
}

@Composable
internal fun reasonWords(what: String, why: CallResult.Failure): String = when (why) {
    CallResult.Offline -> stringResource(R.string.first_offline, what)
    is CallResult.Refused -> why.message ?: what
}

/** How wide a poster of a row is: wider in a wide window, and with large text. */
@Composable
internal fun posterWidth(wide: Boolean): Dp {
    val width = if (wide) 150.dp else 128.dp
    return width * LocalDensity.current.fontScale.coerceIn(1f, LARGE_TEXT)
}

private const val LARGE_TEXT = 1.5f
private val ROOMY = 560.dp
