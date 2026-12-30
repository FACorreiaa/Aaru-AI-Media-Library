package app.aaru.feature.firstrun

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.MainButton
import app.aaru.design.Muted
import app.aaru.design.OutlineButton
import app.aaru.design.SectionTitle
import app.aaru.feature.firstrun.StartedImport.Stands
import app.aaru.shelf.sourceName

/** The import, whose [pages] the app puts here, over the flow's own way on. An import goes on behind the flow. */
@Composable
internal fun HistoryScreen(
    state: FirstRunState,
    on: FirstRunCallbacks,
    pages: @Composable (HistoryPlace) -> Unit,
    modifier: Modifier = Modifier
) = Surface(modifier.fillMaxSize(), color = AaruTheme.colors.paper, contentColor = AaruTheme.colors.ink) {
    val foot = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
    Column {
        Box(
            Modifier
                .weight(1f)
                .consumeWindowInsets(foot)
        ) {
            pages(
                remember(state.opening, state.busy, on) {
                    HistoryPlace(state.opening, on.moves.onBack) {
                        SkipButton(on.moves.onSkip, enabled = !state.busy)
                    }
                }
            )
        }
        Foot(
            {
                val progress = importProgress(state.imports)
                val note = when (progress) {
                    ImportProgress.None, ImportProgress.Landed -> null
                    ImportProgress.Matching -> R.string.first_history_matching
                    ImportProgress.Waiting -> R.string.first_history_waiting
                }
                note?.let { Muted(stringResource(it)) }
                val says = if (progress == ImportProgress.None) R.string.first_history_skip else R.string.first_continue
                MainButton(stringResource(says), on.moves.onNext, working = state.busy)
            },
            Modifier
                .windowInsetsPadding(foot)
                .padding(horizontal = AaruSpace.large)
        )
    }
}

/** An import from an earlier visit, on the first screen. */
@Composable
internal fun StartedCard(started: StartedImport, onResume: () -> Unit) = Surface(
    shape = MaterialTheme.shapes.large,
    color = AaruTheme.colors.surface,
    contentColor = AaruTheme.colors.ink
) {
    val words = when (started.stands) {
        Stands.Waiting -> listOf(R.string.first_waiting, R.string.first_waiting_note, R.string.first_waiting_open)
        Stands.Matching -> listOf(R.string.first_matching, R.string.first_matching_note, R.string.first_matching_open)
        Stands.Landed -> listOf(R.string.first_landed, R.string.first_landed_note, R.string.first_landed_open)
    }
    val (title, note, action) = words
    Column(Modifier.padding(AaruSpace.large), verticalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
        SectionTitle(stringResource(title, stringResource(started.job.sourceName)))
        Text(stringResource(note), color = AaruTheme.colors.muted, style = MaterialTheme.typography.bodyMedium)
        OutlineButton(stringResource(action), onResume)
    }
}
