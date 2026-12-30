package app.aaru.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.AgentPlan
import app.aaru.api.generated.models.ListSummary
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.LoadFailed
import app.aaru.design.Muted
import app.aaru.design.Owl
import app.aaru.design.OwlMessage
import app.aaru.design.R as Design
import app.aaru.design.ToastHost
import app.aaru.shelf.AiringSheet
import app.aaru.shelf.failureWords
import app.aaru.shelf.writing

/** What to watch, read and listen to next, from the user's own library, and then what is out there. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreen(
    state: HomeState,
    toasts: SnackbarHostState,
    on: HomeCallbacks,
    modifier: Modifier = Modifier,
    requests: RequestsState = RequestsState(),
    onAnswer: (AgentPlan, Boolean) -> Unit = { _, _ -> },
    composer: @Composable () -> Unit = {}
) {
    var pulled by remember { mutableStateOf(false) }
    if (!state.loading) pulled = false
    Scaffold(
        modifier,
        topBar = { HomeBar(on.to.beyond.onSearch) },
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
                .fillMaxSize()
        ) {
            when (val content = state.content) {
                HomeContent.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))

                is HomeContent.Failed -> Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center
                ) {
                    LoadFailed(stringResource(R.string.home_failed), failureWords(content.why), on.onRefresh)
                }

                is HomeContent.Rows -> {
                    val captures = content.sides.waiting
                    val waiting = @Composable { WaitingForYou(captures, requests, on.to, onAnswer) }
                    val any = captures.isNotEmpty() || requests.requests.isNotEmpty()
                    Rows(state, content, on, waiting.takeIf { any }, composer)
                }
            }
        }
    }
    state.opened?.let { airing ->
        AiringSheet(
            airing,
            state.now,
            pending = airing.writing in state.pending,
            onMark = { on.airing.onMark(airing, it) },
            onShow = {
                on.airing.onOpen(null)
                on.to.onOpen(airing.libraryItemId)
            },
            onClose = { on.airing.onOpen(null) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeBar(onSearch: () -> Unit) {
    TopAppBar(
        title = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Owl(
                    Modifier
                        .height(36.dp)
                        .clearAndSetSemantics { }
                )
                Text(
                    stringResource(R.string.home_title),
                    Modifier.semantics { heading() },
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        actions = {
            IconButton(onSearch) {
                Icon(painterResource(Design.drawable.ic_search), stringResource(R.string.home_search))
            }
        },
        windowInsets = WindowInsets.statusBars,
        colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = AaruTheme.colors.paper)
    )
}

@Composable
private fun Rows(
    state: HomeState,
    rows: HomeContent.Rows,
    on: HomeCallbacks,
    waiting: (@Composable () -> Unit)?,
    composer: @Composable () -> Unit
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val sizes = CardSizes.of(maxWidth)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = AaruSpace.section),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.xxlarge)
    ) {
        item("field") { Field(state, rows) }
        item("composer") { Box(Modifier.padding(horizontal = AaruSpace.large)) { composer() } }
        if (waiting != null) {
            item("waiting") { Box(Modifier.padding(horizontal = AaruSpace.large)) { waiting() } }
        }
        rows.tonight?.let { tonight ->
            item("tonight") {
                TonightCard(
                    tonight,
                    state,
                    sizes.isWide,
                    on,
                    Modifier.padding(horizontal = AaruSpace.large)
                )
            }
        }
        if (rows.isEmpty) item("welcome") { Welcome(rows.isBlank, on.to) }
        ownRows(rows, state, sizes, on)
        rows.sides.lastImport?.let { job ->
            item("import") {
                LastImport(job, { on.to.onImport(job.id) }, Modifier.padding(horizontal = AaruSpace.large))
            }
        }
        summary(rows, on)
        lists(rows.sides.lists, on.to)
        discover(rows.discover, sizes, on)
    }
}

/** "Thursday evening · 3 in progress · 2 airing today", and why the rows may be out of date. */
@Composable
private fun Field(state: HomeState, rows: HomeContent.Rows) {
    Column(
        Modifier.padding(horizontal = AaruSpace.large),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.small)
    ) {
        Muted(fieldWords(state.now, rows))
        state.behind?.let { why ->
            val offline = why == CallResult.Offline
            Row(
                horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painterResource(if (offline) Design.drawable.ic_offline else Design.drawable.ic_problem),
                    contentDescription = null,
                    Modifier.size(18.dp),
                    tint = AaruTheme.colors.muted
                )
                Muted(stringResource(if (offline) R.string.home_offline else R.string.home_not_updated))
            }
        }
    }
}

@Composable
private fun Welcome(isBlank: Boolean, to: HomePlaces) = OwlMessage(
    stringResource(if (isBlank) R.string.home_blank_title else R.string.home_empty_title),
    stringResource(R.string.home_empty_body)
) {
    TextButton(to.beyond.onSearch) { Text(stringResource(R.string.home_empty_search)) }
    if (isBlank) {
        TextButton({ to.onImport(null) }) { Text(stringResource(R.string.home_empty_import)) }
    } else {
        TextButton({ to.beyond.onLibrary(null) }) { Text(stringResource(R.string.home_empty_library)) }
    }
}

private fun LazyListScope.summary(rows: HomeContent.Rows, on: HomeCallbacks) {
    if (rows.isBlank) return
    rows.week?.let { week ->
        item("week") { WeekStrip(week, Modifier.padding(horizontal = AaruSpace.large)) }
    }
    rows.counts?.let { counts -> item("counts") { CountChips(counts, on.to.beyond.onLibrary) } }
}

private fun LazyListScope.lists(lists: List<ListSummary>, to: HomePlaces) {
    if (lists.isEmpty()) return
    item("lists") {
        HomeRow(
            stringResource(R.string.lists_row),
            lists,
            { it.id.toString() },
            more = stringResource(R.string.lists_row_all),
            onMore = { to.onList(null) }
        ) { list -> ListChip(list) { to.onList(list.id) } }
    }
}

private fun LazyListScope.discover(shelves: List<DiscoverShelf>, sizes: CardSizes, on: HomeCallbacks) {
    if (shelves.isEmpty()) return
    item("discover") {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = AaruSpace.large),
            verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
        ) {
            HorizontalDivider(Modifier.padding(bottom = AaruSpace.xlarge), color = AaruTheme.colors.line)
            Text(
                stringResource(R.string.discover_title),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Muted(stringResource(R.string.discover_body))
        }
    }
    shelves.forEach { shelf ->
        item("discover ${shelf.row.id}", contentType = "discover row") { DiscoverRowOf(shelf, sizes, on) }
    }
}
