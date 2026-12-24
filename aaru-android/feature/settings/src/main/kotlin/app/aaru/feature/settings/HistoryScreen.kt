package app.aaru.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.aaru.api.generated.models.Action
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.LoadFailed
import app.aaru.design.OwlMessage
import app.aaru.design.R as Design
import app.aaru.design.ToastHost

/** Every library write, newest first, who made it, and Undo while it can be taken back (UX-060). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryScreen(
    state: HistoryState,
    toasts: SnackbarHostState,
    on: HistoryCallbacks,
    modifier: Modifier = Modifier
) {
    var asked by rememberSaveable { mutableStateOf<String?>(null) }
    var pulled by remember { mutableStateOf(false) }
    if (!state.loading) pulled = false
    Scaffold(
        modifier,
        topBar = { HistoryBar(on.onBack) },
        snackbarHost = { ToastHost(toasts) },
        contentWindowInsets = WindowInsets()
    ) { inside ->
        PullToRefreshBox(
            isRefreshing = pulled && state.loading,
            onRefresh = {
                pulled = true
                on.onRefresh()
            },
            modifier = Modifier
                .padding(inside)
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            val actions = state.actions
            when {
                actions == null && state.failed != null -> Filling {
                    LoadFailed(stringResource(R.string.history_failed), words(state.failed), on.onRefresh)
                }

                actions == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))

                actions.isEmpty() -> Filling {
                    OwlMessage(
                        stringResource(R.string.history_empty_title),
                        stringResource(R.string.history_empty_body)
                    )
                }

                else -> Actions(actions, state) { asked = it.id.toString() }
            }
        }
    }
    state.actions?.find { it.id.toString() == asked && it.canUndo }?.let { action ->
        UndoDialog(
            action,
            onUndo = {
                asked = null
                on.onUndo(action)
            },
            onCancel = { asked = null }
        )
    }
}

/** It scrolls, so it can be pulled to try again. */
@Composable
private fun Filling(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter
    ) { content() }
}

@Composable
private fun Actions(actions: List<Action>, state: HistoryState, onAsk: (Action) -> Unit) {
    val list = rememberLazyListState()
    // The list holds on to the row it shows first, so what was just undone would land above the top, unseen.
    val newest = actions.first().id
    DisposableEffect(newest) {
        if (!list.canScrollBackward) list.requestScrollToItem(0)
        onDispose { }
    }
    LazyColumn(
        Modifier
            .widthIn(max = WIDEST)
            .fillMaxHeight(),
        state = list,
        contentPadding = PaddingValues(bottom = AaruSpace.xxlarge)
    ) {
        items(actions, key = { it.id.toString() }) { action ->
            ActionRow(action, state.at, undoing = action.id == state.undoing, waits = state.undoing != null) {
                onAsk(action)
            }
            HorizontalDivider(Modifier.padding(horizontal = AaruSpace.large), color = AaruTheme.colors.line)
        }
    }
}

@Composable
private fun UndoDialog(action: Action, onUndo: () -> Unit, onCancel: () -> Unit) {
    val titles = action.itemIds.size
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.history_ask, action.summary)) },
        text = {
            Text(
                if (titles > 1) {
                    pluralStringResource(R.plurals.history_ask_many, titles, titles)
                } else {
                    stringResource(R.string.history_ask_one)
                }
            )
        },
        confirmButton = { TextButton(onUndo) { Text(stringResource(Design.string.undo)) } },
        dismissButton = { TextButton(onCancel) { Text(stringResource(Design.string.cancel)) } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryBar(onBack: () -> Unit) {
    TopAppBar(
        title = {
            Text(
                stringResource(Design.string.history),
                Modifier.semantics { heading() },
                fontWeight = FontWeight.SemiBold
            )
        },
        navigationIcon = {
            IconButton(onBack) { Icon(painterResource(Design.drawable.ic_back), stringResource(Design.string.back)) }
        },
        windowInsets = WindowInsets.statusBars,
        colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = AaruTheme.colors.paper)
    )
}

@Composable
private fun words(why: CallResult.Failure): String = when (why) {
    CallResult.Offline -> stringResource(Design.string.offline)
    is CallResult.Refused -> why.message ?: stringResource(Design.string.went_wrong)
}
