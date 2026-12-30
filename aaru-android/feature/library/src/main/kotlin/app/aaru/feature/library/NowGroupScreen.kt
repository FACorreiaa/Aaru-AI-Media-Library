package app.aaru.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.data.library.NowWrite
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.ChoiceStrip
import app.aaru.design.Muted
import app.aaru.design.OwlMessage
import app.aaru.design.Poster
import app.aaru.design.R as Design
import app.aaru.design.SectionTitle
import app.aaru.design.ToastHost
import app.aaru.design.isPhoneWindow
import app.aaru.design.whole
import app.aaru.rules.MediaKind
import app.aaru.rules.NowGroup
import app.aaru.rules.NowItem
import app.aaru.rules.NowSort
import app.aaru.rules.NowStep
import app.aaru.shelf.NowCard
import app.aaru.shelf.ProgressBar
import app.aaru.shelf.TitleTaps
import app.aaru.shelf.opens
import app.aaru.shelf.progressWords
import app.aaru.shelf.stepWords
import app.aaru.shelf.write
import java.time.ZonedDateTime

/** A visit to a group's page: which group, narrowed how, and whether it starts at the backlog. */
internal data class NowVisit(val group: NowGroup, val kind: MediaKind? = null, val atBacklog: Boolean = false)

internal class NowGroupCallbacks(
    val onBack: () -> Unit = {},
    val onRows: (Boolean) -> Unit = {},
    val onOpen: (LibraryEntry) -> Unit = {},
    val onStep: (NowItem, NowWrite) -> Unit = { _, _ -> }
)

/**
 * Everything in progress in one group (APP-018), with what airs next. Anime an import brought in and
 * the user never touched waits apart, closed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NowGroupScreen(
    visit: NowVisit,
    state: NowGroupState,
    toasts: SnackbarHostState,
    on: NowGroupCallbacks,
    modifier: Modifier = Modifier,
    now: ZonedDateTime = ZonedDateTime.now()
) {
    // One card fills a phone's screen, so there it is rows until the user chooses.
    val showsRows = state.showsRows ?: isPhoneWindow()
    var kind by rememberSaveable { mutableStateOf(visit.kind) }
    var sort by rememberSaveable { mutableStateOf(NowSort.Recent) }
    var showsBacklog by rememberSaveable { mutableStateOf(visit.atBacklog) }
    val titles = remember(state.entries, state.facts, kind, sort) { state.titles(visit.group, kind, sort) }
    val scroll = rememberLazyGridState()
    var placed by rememberSaveable { mutableStateOf(!visit.atBacklog) }
    LaunchedEffect(titles.backlog.isEmpty()) {
        if (!placed && titles.backlog.isNotEmpty()) {
            // The kinds strip, the first heading and its titles come before the backlog's heading.
            scroll.scrollToItem(1 + if (titles.active.isEmpty()) 0 else titles.active.size + 1)
            placed = true
        }
    }
    Scaffold(
        modifier,
        topBar = { GroupBar(visit.group, showsRows, sort, { sort = it }, on) },
        snackbarHost = { ToastHost(toasts) },
        contentWindowInsets = WindowInsets()
    ) { inside ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(ROW_WIDTH),
            modifier = Modifier
                .padding(inside)
                .fillMaxSize(),
            state = scroll,
            contentPadding = PaddingValues(vertical = AaruSpace.small),
            verticalArrangement = Arrangement.spacedBy(if (showsRows) 0.dp else AaruSpace.large)
        ) {
            val titlesOf = { items: List<NowItem> -> nowItems(items, state, showsRows, on, now) }
            whole("kinds") {
                if (visit.group.kinds.size > 1) {
                    ChoiceStrip(kindChoices(visit.group.kinds), kind, {
                        kind = it
                    }, stringResource(R.string.library_kinds))
                }
            }
            if (titles.active.isEmpty() && titles.backlog.isEmpty()) {
                whole("empty") {
                    OwlMessage(stringResource(visit.group.emptyTitle), stringResource(R.string.now_empty_body))
                }
            }
            if (titles.active.isNotEmpty() && titles.backlog.isNotEmpty()) {
                whole("keeping up") {
                    SectionTitle(
                        stringResource(R.string.now_keeping_up),
                        Modifier.padding(horizontal = AaruSpace.large)
                    )
                }
            }
            titlesOf(titles.active)
            if (titles.backlog.isNotEmpty()) {
                whole("backlog") { BacklogHeader(titles.backlog.size, showsBacklog) { showsBacklog = !showsBacklog } }
                if (showsBacklog) titlesOf(titles.backlog)
            }
        }
    }
}

private fun LazyGridScope.nowItems(
    items: List<NowItem>,
    state: NowGroupState,
    showsRows: Boolean,
    on: NowGroupCallbacks,
    now: ZonedDateTime
) = items(items, key = { it.entry.id.toString() }, contentType = { showsRows }) { item ->
    val lines = factLines(item, state.facts[item.entry.id], now)
    val pending = item.entry.id in state.pending
    val taps = TitleTaps(on.onOpen)
    val padded = Modifier
        .animateItem()
        .padding(horizontal = AaruSpace.large)
    if (showsRows) {
        NowRow(item, pending, taps, { on.onStep(item, it) }, padded, lines)
    } else {
        NowCard(item, pending, taps, { on.onStep(item, it) }, padded, lines)
    }
}

@Composable
private fun BacklogHeader(count: Int, shown: Boolean, onToggle: () -> Unit) {
    Column(Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.small)) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            SectionTitle(stringResource(R.string.now_backlog_title))
            TextButton(onToggle) {
                Text(
                    if (shown) {
                        stringResource(
                            R.string.now_backlog_hide
                        )
                    } else {
                        stringResource(R.string.now_backlog_show, count)
                    }
                )
            }
        }
        Text(
            stringResource(R.string.now_backlog_body),
            color = AaruTheme.colors.muted,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

/** A dense row: the title, how far along, the facts, and the next step at its end. */
@Composable
private fun NowRow(
    item: NowItem,
    pending: Boolean,
    taps: TitleTaps,
    onStep: (NowWrite) -> Unit,
    modifier: Modifier = Modifier,
    lines: List<String> = emptyList()
) {
    Row(
        modifier.padding(vertical = AaruSpace.small),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier
                .weight(1f)
                .opens(item.entry, taps),
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Poster(item.entry.title.posterUrl, item.kind, Modifier.width(44.dp))
            Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)) {
                Text(
                    item.entry.title.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Muted(progressWords(item))
                ProgressBar(item, Modifier.width(96.dp))
                lines.forEach { Muted(it) }
            }
        }
        // A book's page is asked for on its card; here a book is finished.
        val step = item.steps.first { it != NowStep.Page }
        step.write?.let { write ->
            IconButton({ onStep(write) }, enabled = !pending) {
                Icon(
                    painterResource(Design.drawable.ic_check_circle),
                    stringResource(R.string.now_step_on, stepWords(step, item.kind), item.entry.title.title),
                    tint = if (pending) AaruTheme.colors.muted else AaruTheme.colors.accent
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupBar(
    group: NowGroup,
    showsRows: Boolean,
    sort: NowSort,
    onSort: (NowSort) -> Unit,
    on: NowGroupCallbacks
) {
    TopAppBar(
        title = {
            Text(stringResource(group.label), Modifier.semantics { heading() }, fontWeight = FontWeight.SemiBold)
        },
        navigationIcon = {
            IconButton(on.onBack) { Icon(painterResource(Design.drawable.ic_back), stringResource(Design.string.back)) }
        },
        actions = {
            SortMenu(group, sort, onSort)
            RowsButton(showsRows, on.onRows)
        },
        windowInsets = WindowInsets.statusBars,
        colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = AaruTheme.colors.paper)
    )
}

@Composable
private fun SortMenu(group: NowGroup, sort: NowSort, onSort: (NowSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val sorts = NowSort.entries.filter { group == NowGroup.Watching || it != NowSort.AirsNext }
    Column {
        IconButton({ open = true }) {
            Icon(painterResource(Design.drawable.ic_sort), stringResource(R.string.now_sort))
        }
        DropdownMenu(open, { open = false }) {
            sorts.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.label(group))) },
                    onClick = {
                        open = false
                        onSort(option)
                    },
                    modifier = Modifier.semantics { selected = option == sort },
                    trailingIcon = {
                        if (option == sort) Icon(painterResource(Design.drawable.ic_check), contentDescription = null)
                    }
                )
            }
        }
    }
}

private fun NowSort.label(group: NowGroup): Int = when (this) {
    NowSort.Recent -> if (group == NowGroup.Watching) R.string.now_sort_watched else R.string.now_sort_recent
    NowSort.AirsNext -> R.string.now_sort_airs
    NowSort.Title -> R.string.now_sort_title
}

private val NowGroup.emptyTitle: Int
    get() = when (this) {
        NowGroup.Watching -> R.string.now_empty_watching
        NowGroup.Reading -> R.string.now_empty_reading
        NowGroup.Listening -> R.string.now_empty_listening
    }
