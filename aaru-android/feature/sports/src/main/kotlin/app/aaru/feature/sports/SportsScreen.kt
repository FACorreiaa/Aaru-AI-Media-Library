package app.aaru.feature.sports

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruTheme
import app.aaru.design.AskAaruButton
import app.aaru.design.Filling
import app.aaru.design.OwlMessage
import app.aaru.design.R as Design
import app.aaru.design.Segments
import app.aaru.design.ToastHost
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.drop

@Composable
internal fun SportsScreen(
    state: SportsState,
    toasts: SnackbarHostState,
    on: SportsCallbacks,
    modifier: Modifier = Modifier
) = SportsPage(
    stringResource(R.string.sports_title),
    toasts,
    on.to.onBack,
    modifier,
    actions = {
        AskAaruButton("sports")
        if (!state.isOff) {
            IconButton(on.to.onFind) {
                Icon(painterResource(Design.drawable.ic_search), stringResource(R.string.sports_find))
            }
        }
    }
) {
    if (state.isOff) {
        Filling { OwlMessage(stringResource(R.string.sports_off), stringResource(R.string.sports_off_body)) }
    } else {
        Segments(
            listOf(
                SportsView.Favorites to stringResource(R.string.sports_favorites),
                SportsView.All to stringResource(R.string.sports_all),
                SportsView.Tables to stringResource(R.string.sports_tables)
            ),
            state.place.view,
            on.onView,
            stringResource(R.string.sports_views)
        )
        if (state.place.view == SportsView.Tables) TablesPane(state, on) else Days(state, on)
    }
}

/** A page of Sports: its name, the way back, and whatever it holds, no wider than is comfortable to read. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SportsPage(
    title: String,
    toasts: SnackbarHostState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) = Scaffold(
    modifier,
    topBar = {
        TopAppBar(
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
                IconButton(onBack) {
                    Icon(painterResource(Design.drawable.ic_back), stringResource(Design.string.back))
                }
            },
            actions = { actions() },
            windowInsets = WindowInsets.statusBars,
            colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = AaruTheme.colors.paper)
        )
    },
    snackbarHost = { ToastHost(toasts) },
    contentWindowInsets = WindowInsets()
) { inside ->
    Box(Modifier.padding(inside).fillMaxSize(), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = WIDEST).fillMaxWidth(), content = content)
    }
}

/** The days, one at a time. A swipe goes to the day beside it. */
@Composable
private fun ColumnScope.Days(state: SportsState, on: SportsCallbacks) {
    DayBar(state, on.onDay)
    val span = state.span
    // At midnight the days there are move on by one, and every page with them.
    key(span.first) {
        val place by rememberUpdatedState(state.place)
        val pages = ChronoUnit.DAYS.between(span.first, span.last).toInt() + 1
        val pager = rememberPagerState(ChronoUnit.DAYS.between(span.first, state.place.day).toInt()) { pages }
        LaunchedEffect(pager, state.place.jumps) {
            val page = ChronoUnit.DAYS.between(span.first, place.day).toInt()
            if (pager.currentPage != page) pager.scrollToPage(page)
        }
        LaunchedEffect(pager, on) {
            snapshotFlow { pager.settledPage }.drop(1).collect {
                val day = span.first.plusDays(it.toLong())
                if (day != place.day) on.onSwiped(day)
            }
        }
        HorizontalPager(pager, Modifier.weight(1f), key = { it }) { page ->
            val day = span.first.plusDays(page.toLong())
            if (state.place.view == SportsView.All) AllPane(day, state, on) else FavoritesPane(day, state, on)
        }
    }
}

private val WIDEST = 720.dp
