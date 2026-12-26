package app.aaru.feature.lists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.LoadFailed
import app.aaru.design.Muted
import app.aaru.design.OwlMessage
import app.aaru.design.R as Design
import app.aaru.shelf.failureWords

/** The widest a column of lines gets: past it the eye loses its line. */
internal val WIDEST = 720.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ListsBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit) = TopAppBar(
    title = {
        Text(
            title,
            Modifier.semantics { heading() },
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    },
    navigationIcon = {
        IconButton(onBack) { Icon(painterResource(Design.drawable.ic_back), stringResource(Design.string.back)) }
    },
    actions = actions,
    windowInsets = WindowInsets.statusBars,
    colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = AaruTheme.colors.paper)
)

/** Only a pull shows that it is loading: a read nobody asked for goes by unseen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Refreshing(
    loading: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    var pulled by remember { mutableStateOf(false) }
    if (!loading) pulled = false
    PullToRefreshBox(
        isRefreshing = pulled && loading,
        onRefresh = {
            pulled = true
            onRefresh()
        },
        modifier = modifier.fillMaxSize(),
        content = content
    )
}

/** Nothing has come yet: it is on its way, or [why] says why not. */
@Composable
internal fun BoxScope.NotHere(why: CallResult.Failure?, title: String, onRetry: () -> Unit) {
    if (why == null) {
        CircularProgressIndicator(Modifier.align(Alignment.Center))
    } else {
        Filling { LoadFailed(title, failureWords(why), onRetry) }
    }
}

/** In place of the lines, and it scrolls: large text fits, and a pull still refreshes. */
@Composable
internal fun Filling(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.Center,
    content = content
)

/** Why what shows may be out of date. */
@Composable
internal fun Behind(why: CallResult.Failure) {
    val offline = why == CallResult.Offline
    Row(
        Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.xsmall),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painterResource(if (offline) Design.drawable.ic_offline else Design.drawable.ic_problem),
            contentDescription = null,
            Modifier.size(18.dp),
            tint = AaruTheme.colors.muted
        )
        Muted(stringResource(if (offline) R.string.lists_offline else R.string.lists_not_updated))
    }
}

@Composable
internal fun NoResults(words: String) = OwlMessage(
    stringResource(R.string.lists_no_results, words.trim()),
    stringResource(R.string.lists_no_results_body)
)
