package app.aaru.feature.library

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.aaru.design.AaruTheme
import app.aaru.design.AskAaruButton
import app.aaru.design.LoadFailed
import app.aaru.design.OwlMessage
import app.aaru.design.R as Design
import app.aaru.design.ToastHost
import app.aaru.rules.kind
import app.aaru.shelf.ShelfTitle
import app.aaru.shelf.TitleSheet
import app.aaru.shelf.TitleTaps
import app.aaru.shelf.failureWords

/** The whole library: what the user is in the middle of, then every title, narrowed by kind, status and words. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryScreen(
    state: LibraryState,
    words: TextFieldState,
    toasts: SnackbarHostState,
    on: LibraryCallbacks,
    modifier: Modifier = Modifier
) {
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    var pulled by remember { mutableStateOf(false) }
    if (!state.syncing) pulled = false
    Scaffold(
        modifier.imePadding(),
        topBar = { LibraryBar(state, on) },
        snackbarHost = { ToastHost(toasts) },
        contentWindowInsets = WindowInsets()
    ) { inside ->
        PullToRefreshBox(
            isRefreshing = pulled && state.syncing,
            onRefresh = {
                pulled = true
                on.onRefresh()
            },
            modifier = Modifier
                .padding(inside)
                .fillMaxSize()
        ) {
            when (val content = state.content) {
                LibraryContent.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))

                is LibraryContent.Failed -> Filling {
                    LoadFailed(stringResource(R.string.library_failed_title), failureWords(content.why), on.onRefresh)
                }

                LibraryContent.Empty -> Filling {
                    OwlMessage(
                        stringResource(R.string.library_empty_title),
                        stringResource(R.string.library_empty_body)
                    ) {
                        TextButton(on.to.onSearch) { Text(stringResource(R.string.library_empty_search)) }
                        TextButton(on.to.onImport) { Text(stringResource(R.string.library_empty_import)) }
                        TextButton(on.to.onLists) { Text(stringResource(R.string.library_lists)) }
                    }
                }

                LibraryContent.NothingMatches, is LibraryContent.Titles ->
                    LibraryShelf(state, words, on, TitleTaps(on.titles.onOpen, onMore = { opened = it.id.toString() }))
            }
        }
    }
    val titles = (state.content as? LibraryContent.Titles)?.let { shown ->
        shown.titles.map { it.entry } + shown.now.flatMap { now -> (now.active + now.backlog).map { it.entry } }
    }
    val entry = opened?.let { id -> titles?.find { it.id.toString() == id } }
    val kind = entry?.title?.kind
    if (entry != null && kind != null) {
        TitleSheet(
            ShelfTitle(entry, kind),
            pending = entry.id in state.pending,
            onMarkWatched = { on.titles.onMarkWatched(entry) },
            onList = { on.titles.onList(entry) },
            onRemove = { on.titles.onRemove(entry) },
            onClose = { opened = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryBar(state: LibraryState, on: LibraryCallbacks) {
    TopAppBar(
        title = {
            Text(
                stringResource(R.string.library_title),
                Modifier.semantics { heading() },
                fontWeight = FontWeight.SemiBold
            )
        },
        actions = {
            AskAaruButton("library")
            RowsButton(state.showsRows, on.onRows)
            IconButton(on.to.onSearch) {
                Icon(painterResource(Design.drawable.ic_search), stringResource(R.string.library_search))
            }
        },
        windowInsets = WindowInsets.statusBars,
        colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = AaruTheme.colors.paper)
    )
}

/** Shows the layout a tap changes to. */
@Composable
internal fun RowsButton(showsRows: Boolean, onRows: (Boolean) -> Unit) {
    IconButton({ onRows(!showsRows) }) {
        Icon(
            painterResource(if (showsRows) Design.drawable.ic_grid else Design.drawable.ic_rows),
            stringResource(if (showsRows) R.string.library_show_posters else R.string.library_show_rows)
        )
    }
}
