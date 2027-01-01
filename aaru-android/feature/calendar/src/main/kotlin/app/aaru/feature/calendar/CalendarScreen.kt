package app.aaru.feature.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.TabBar
import app.aaru.design.ToastHost
import app.aaru.rules.CalendarLook
import app.aaru.rules.CalendarView
import app.aaru.shelf.AiringSheet
import app.aaru.shelf.writing

/** From this width the week is seven columns, and the month has its agenda beside it. */
private val WIDE = 760.dp

/** What the user's shows air: by week, by month, and what they have missed. */
@Composable
internal fun CalendarScreen(
    state: CalendarState,
    toasts: SnackbarHostState,
    on: CalendarCallbacks,
    modifier: Modifier = Modifier
) = BoxWithConstraints(modifier) {
    val isWide = maxWidth >= WIDE
    var filters by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = { TabBar(stringResource(R.string.calendar_title), "calendar") },
        snackbarHost = { ToastHost(toasts) },
        contentWindowInsets = WindowInsets()
    ) { inside ->
        val look = state.look
        if (look == null) {
            Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        } else {
            Column(Modifier.padding(inside)) {
                Views(look.view) { view -> on.onLook { it.copy(view = view) } }
                CalendarSteps(state, isWide, on.onMove, onFilters = { filters = true })
                Notices(state)
                Refreshes(state.airings.loading, on.onRefresh) { CalendarBody(state, look, isWide, on) }
            }
        }
    }
    if (filters) state.look?.let { FilterSheet(it, on, onClose = { filters = false }) }
    state.opened?.let { airing ->
        AiringSheet(
            airing,
            state.now,
            pending = airing.writing in state.pending,
            onMark = { on.onMark(airing, it) },
            onShow = {
                on.onAiring(null)
                on.to.onOpen(airing.libraryItemId)
            },
            onClose = { on.onAiring(null) }
        )
    }
}

@Composable
private fun CalendarBody(state: CalendarState, look: CalendarLook, isWide: Boolean, on: CalendarCallbacks) =
    when (look.view) {
        CalendarView.Week -> if (isWide) WideWeek(state, look, on) else DayPager(state, look, on)
        CalendarView.Month -> if (isWide) WideMonth(state, look, on) else PhoneMonth(state, look, on)
        CalendarView.Missed -> Missed(state, on)
    }

@Composable
private fun Views(selected: CalendarView, onSelect: (CalendarView) -> Unit) {
    val label = stringResource(R.string.calendar_view)
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        SingleChoiceSegmentedButtonRow(
            Modifier
                .padding(horizontal = AaruSpace.large, vertical = AaruSpace.xsmall)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .semantics { contentDescription = label }
        ) {
            CalendarView.entries.forEachIndexed { index, view ->
                SegmentedButton(
                    selected = view == selected,
                    onClick = { onSelect(view) },
                    shape = SegmentedButtonDefaults.itemShape(index, CalendarView.entries.size),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = AaruTheme.colors.ink,
                        activeContentColor = AaruTheme.colors.paper,
                        activeBorderColor = AaruTheme.colors.ink,
                        inactiveBorderColor = AaruTheme.colors.lineStrong
                    ),
                    icon = {}
                ) { Text(viewWords(view), maxLines = 1) }
            }
        }
    }
}

/** Why some of it may be missing. */
@Composable
private fun Notices(state: CalendarState) {
    state.behind?.let { why ->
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
            Muted(stringResource(if (offline) R.string.calendar_offline else R.string.calendar_not_updated))
        }
    }
    val waiting = state.airings.pendingShows
    if (waiting > 0) {
        Muted(
            pluralStringResource(R.plurals.calendar_loading_shows, waiting, waiting),
            Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.xsmall)
        )
    }
}

/** Turns only for a pull: a load of its own shows nothing over what is there. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Refreshes(loading: Boolean, onRefresh: () -> Unit, content: @Composable () -> Unit) {
    var pulled by remember { mutableStateOf(false) }
    var began by remember { mutableStateOf(false) }
    if (pulled && loading) began = true
    if (began && !loading) {
        pulled = false
        began = false
    }
    PullToRefreshBox(
        isRefreshing = pulled,
        onRefresh = {
            pulled = true
            onRefresh()
        },
        modifier = Modifier.fillMaxSize()
    ) { content() }
}
