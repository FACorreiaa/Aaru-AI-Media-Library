package app.aaru.feature.title

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.AskAaruButton
import app.aaru.design.LoadFailed
import app.aaru.design.Muted
import app.aaru.design.OwlMessage
import app.aaru.design.R as Design
import app.aaru.design.RemoveDialog
import app.aaru.design.ToastHost
import app.aaru.design.whole
import app.aaru.rules.MediaKind
import app.aaru.rules.canMarkWatched

/** One title as a room (DESIGN.md §4): what it is, the next step, the user's own layer, and the catalog's. */
@Composable
internal fun TitleScreen(
    content: TitleContent,
    toasts: SnackbarHostState,
    on: TitleCallbacks,
    modifier: Modifier = Modifier
) {
    val room = content as? TitleContent.Room
    var shown by rememberSaveable { mutableStateOf<Pair<Int, Int>?>(null) }
    var opened by rememberSaveable { mutableStateOf<Set<Int>?>(null) }
    val ready = room?.seasons != null
    // Only the season being watched starts open. It stays so when its last episode is ticked.
    LaunchedEffect(ready) { if (ready && opened == null) opened = setOfNotNull(room.next?.season) }
    val view = SeasonsView(
        open = opened.orEmpty(),
        onOpen = { number -> opened = opened.orEmpty().let { if (number in it) it - number else it + number } },
        onEpisode = { shown = it.season to it.number }
    )
    Scaffold(
        // Around all of it, so a toast stands over the keyboard too.
        modifier.imePadding(),
        topBar = { TitleBar(room, on) },
        snackbarHost = { ToastHost(toasts) },
        contentWindowInsets = WindowInsets()
    ) { inside ->
        Box(
            Modifier
                .padding(inside)
                .fillMaxSize()
        ) {
            when (content) {
                TitleContent.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))

                TitleContent.Gone ->
                    OwlMessage(stringResource(R.string.title_gone), stringResource(R.string.title_gone_body))

                is TitleContent.Missing ->
                    LoadFailed(stringResource(R.string.title_missing), words(content.why), on.onRetry)

                is TitleContent.Room -> Room(content, view, on)
            }
        }
    }
    val episode = shown?.let { EpisodeRef(it.first, it.second) }
    if (room != null && episode != null) {
        EpisodeSheet(
            room,
            episode,
            onTick = on.episodes.onTick,
            onShow = { shown = it.season to it.number },
            onClose = { shown = null }
        )
    }
}

/** One column on a phone. With room for two, the user's own layer stands beside the title's. */
@Composable
private fun Room(room: TitleContent.Room, view: SeasonsView, on: TitleCallbacks) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (maxWidth >= TWO_COLUMNS) {
            Row(
                Modifier
                    .widthIn(max = WIDEST)
                    .fillMaxSize()
            ) {
                PageGrid(Modifier.weight(1f)) {
                    top(room, on, wide = true)
                    catalog(room, view, on)
                }
                Column(
                    Modifier
                        .width(SIDE)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(end = AaruSpace.large, top = AaruSpace.small, bottom = AaruSpace.xxlarge),
                    verticalArrangement = Arrangement.spacedBy(AaruSpace.large)
                ) {
                    YoursPanel(room, on.item)
                    NotesPanel(room.entry.notes, on.item.onNote)
                    if (room.hasAgain) AgainPanel(room, on)
                }
            }
        } else {
            PageGrid(Modifier.widthIn(max = ONE_COLUMN)) {
                top(room, on, wide = false)
                part("yours") { YoursPanel(room, on.item) }
                part("notes") { NotesPanel(room.entry.notes, on.item.onNote) }
                if (room.hasAgain) part("again") { AgainPanel(room, on) }
                catalog(room, view, on)
            }
        }
    }
}

/** The page's one scroll. Its columns are the season map's, and everything else spans them. */
@Composable
private fun PageGrid(modifier: Modifier = Modifier, content: LazyGridScope.() -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(cellWidth()),
        modifier = modifier.fillMaxHeight(),
        contentPadding = PaddingValues(
            start = AaruSpace.large,
            end = AaruSpace.large,
            top = AaruSpace.small,
            bottom = AaruSpace.xxlarge
        ),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.xsmall),
        content = content
    )
}

/** With the gap, a cell is 48 dp to a finger. It widens with the text, so a number of four digits fits. */
@Composable
private fun cellWidth(): Dp = with(LocalDensity.current) { CELL_TEXT.toDp() }.coerceAtLeast(CELL)

private fun LazyGridScope.part(key: String, content: @Composable () -> Unit) = whole(key) {
    Box(Modifier.padding(vertical = 6.dp)) { content() }
}

private fun LazyGridScope.top(room: TitleContent.Room, on: TitleCallbacks, wide: Boolean) {
    part("hero") {
        // One item: a line put in above the first would be scrolled past before anyone saw it.
        Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
            room.behind?.let { Behind(it) }
            if (room.kind == MediaKind.Music) AlbumHeader(room.album) else TitleHero(room, wide)
        }
    }
    part("next") { NextStep(room, on) }
}

private val TitleContent.Room.album: Album
    get() = with(entry.title) {
        Album(this.title, posterUrl, this@album.title?.byline ?: byline, year, this@album.title?.genres.orEmpty())
    }

@Composable
private fun Behind(why: CallResult.Failure) {
    val offline = why == CallResult.Offline
    Row(
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painterResource(if (offline) Design.drawable.ic_offline else Design.drawable.ic_problem),
            contentDescription = null,
            tint = AaruTheme.colors.muted
        )
        Muted(stringResource(if (offline) R.string.title_offline else R.string.title_not_updated))
    }
}

private fun LazyGridScope.catalog(room: TitleContent.Room, view: SeasonsView, on: TitleCallbacks) {
    room.title?.synopsis?.takeIf { it.isNotBlank() }?.let { part("about") { AboutPanel(it) } }
    if (room.kind == MediaKind.Music) {
        part("tracks") { TracklistPanel(room.title?.tracks, loading = room.title == null && room.failed == null) }
    }
    room.places?.takeIf { it.hasAny }?.let { part("places") { PlacesPanel(it, on.ways.onOpenPage) } }
    room.world?.let { part("world") { WorldStrip(it, on.ways.onWorld) } }
    room.related?.let { part("related") { RelatedPanel(it, on.ways.related) } }
    room.tree?.let { part("tree") { TreePanel(it, on.ways.onTree) } }
    if (!room.isShow) return
    val seasons = room.seasons
    when {
        seasons != null -> if (seasons.isNotEmpty()) seasons(room, seasons, view, on.episodes)

        room.failed != null -> whole("failed") {
            LoadFailed(stringResource(R.string.episodes_failed), words(room.failed), on.onRetry)
        }

        else -> whole("loading") {
            Box(Modifier.fillMaxWidth().padding(AaruSpace.section), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TitleBar(room: TitleContent.Room?, on: TitleCallbacks) {
    var menu by remember { mutableStateOf(false) }
    var asksRemove by rememberSaveable { mutableStateOf(false) }
    TopAppBar(
        title = {},
        navigationIcon = {
            IconButton(on.onBack) {
                Icon(painterResource(Design.drawable.ic_back), stringResource(Design.string.back))
            }
        },
        actions = {
            AskAaruButton("title", room?.entry?.title?.id)
            if (room != null) {
                IconButton({ menu = true }) {
                    Icon(painterResource(Design.drawable.ic_more), stringResource(R.string.title_more))
                }
                DropdownMenu(menu, { menu = false }) {
                    if (room.isShow && room.run == null && room.entry.canMarkWatched) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.title_mark_show)) },
                            onClick = {
                                menu = false
                                on.episodes.onShow()
                            },
                            enabled = !room.runBusy
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(Design.string.add_to_list)) },
                        onClick = {
                            menu = false
                            on.item.onList()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.title_remove), color = AaruTheme.colors.danger) },
                        onClick = {
                            menu = false
                            asksRemove = true
                        }
                    )
                }
            }
        },
        windowInsets = WindowInsets.statusBars,
        colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = AaruTheme.colors.paper)
    )
    if (asksRemove && room != null) {
        RemoveDialog(
            room.entry.title.title,
            onRemove = {
                asksRemove = false
                on.item.onRemove()
            },
            onCancel = { asksRemove = false }
        )
    }
}

@Composable
internal fun words(why: CallResult.Failure): String = when (why) {
    CallResult.Offline -> stringResource(Design.string.offline)
    is CallResult.Refused -> why.message ?: stringResource(Design.string.went_wrong)
}

private val CELL = 44.dp
private val CELL_TEXT = 38.sp
private val TWO_COLUMNS = 840.dp
private val WIDEST = 1100.dp
private val ONE_COLUMN = 680.dp
private val SIDE = 360.dp
