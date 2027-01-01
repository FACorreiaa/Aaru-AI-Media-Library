package app.aaru.feature.sports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.Filling
import app.aaru.design.LoadFailed
import app.aaru.design.Loading
import app.aaru.design.Muted
import app.aaru.design.Refreshes
import app.aaru.shelf.Behind

/**
 * What [answer] is: [content], or that it is on its way, or that it did not come. [isSilent] says an answer has
 * nothing in it only because the provider did not answer the server.
 */
@Composable
internal fun <T : Any> Answered(
    answer: Answer<T>,
    failed: String,
    onRefresh: () -> Unit,
    isSilent: (T) -> Boolean = { false },
    content: @Composable (T) -> Unit
) = Refreshes(answer.loading, onRefresh) {
    val value = answer.value
    when {
        value != null && !isSilent(value) -> content(value)
        value == null && answer.loading -> Box(Modifier.fillMaxSize()) { Loading() }
        else -> Filling { LoadFailed(failed, troubleWords(answer.problem), onRefresh) }
    }
}

/** That what is below is from before, and why. */
internal fun LazyListScope.behind(problem: CallResult.Failure?) {
    if (problem != null) {
        item("behind") { Behind(problem, Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.small)) }
    }
}

/** One quiet line. While [working], more is on its way. */
@Composable
internal fun QuietLine(text: String, modifier: Modifier = Modifier, working: Boolean = false) = Row(
    modifier.semantics { liveRegion = LiveRegionMode.Polite },
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
    verticalAlignment = Alignment.CenterVertically
) {
    if (working) CircularProgressIndicator(Modifier.size(16.dp).clearAndSetSemantics { }, strokeWidth = 2.dp)
    Muted(text, lines = Int.MAX_VALUE)
}

/** Whose data it is, at the foot of every page. */
internal fun LazyListScope.credit() = item("credit") { Credit(Modifier.padding(AaruSpace.large)) }

@Composable
internal fun Credit(modifier: Modifier = Modifier) =
    Muted(stringResource(R.string.sports_credit), modifier.fillMaxWidth(), small = true)
