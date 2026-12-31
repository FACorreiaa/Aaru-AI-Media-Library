package app.aaru.feature.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.ToastHost
import app.aaru.design.label
import app.aaru.rules.KindShelf
import app.aaru.rules.MediaKind
import app.aaru.rules.discoverProviders
import app.aaru.shelf.CardRow
import app.aaru.shelf.CardSizes
import app.aaru.shelf.PosterCard
import app.aaru.shelf.ShelfTitle
import app.aaru.shelf.TitleTaps

/** Music has a second view beside its albums. [concerts] is what it shows. */
internal class MusicViews(
    val selected: MusicView,
    val onSelect: (MusicView) -> Unit = {},
    val concerts: @Composable () -> Unit
)

internal enum class MusicView { Albums, Concerts }

/**
 * A kind's own page. [composer] is the import box's, which only the page of books has. [music] is null for the
 * other kinds, and where the server has no concerts.
 */
@Composable
internal fun KindScreen(
    state: KindState,
    toasts: SnackbarHostState,
    on: KindCallbacks,
    modifier: Modifier = Modifier,
    music: MusicViews? = null,
    composer: @Composable () -> Unit = {}
) = Scaffold(
    modifier.imePadding(),
    topBar = { KindBar(state, on) },
    snackbarHost = { ToastHost(toasts) },
    contentWindowInsets = WindowInsets()
) { inside ->
    Column(Modifier.padding(inside)) {
        music?.let {
            Segments(
                listOf(
                    MusicView.Albums to stringResource(R.string.music_albums),
                    MusicView.Concerts to stringResource(R.string.music_concerts)
                ),
                it.selected,
                it.onSelect,
                stringResource(R.string.music_view)
            )
        }
        if (music?.selected == MusicView.Concerts) music.concerts() else Titles(state, on, composer)
    }
}

/** The user's shelf of the kind, then the server's rows. */
@Composable
private fun Titles(state: KindState, on: KindCallbacks, composer: @Composable () -> Unit) =
    Refreshes(state.rows.loading, on.onRefresh) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val sizes = CardSizes.of(maxWidth)
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = AaruSpace.medium, bottom = AaruSpace.section),
                verticalArrangement = Arrangement.spacedBy(AaruSpace.xxlarge)
            ) {
                state.books?.let { booksTop(it, on, composer) }
                items(state.shelves, key = { it.status }) { ShelfRow(state.kind, it, sizes, on.to) }
                if (state.holdsNothing) {
                    item("nothing") {
                        Muted(
                            nothingWords(state),
                            Modifier.padding(horizontal = AaruSpace.large),
                            lines = Int.MAX_VALUE
                        )
                    }
                }
                outThere(state, sizes, on)
            }
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KindBar(state: KindState, on: KindCallbacks) = TopAppBar(
    title = {
        Text(
            stringResource(state.kind.label),
            Modifier.semantics { heading() },
            fontWeight = FontWeight.SemiBold
        )
    },
    navigationIcon = {
        IconButton(on.to.onBack) {
            Icon(painterResource(Design.drawable.ic_back), stringResource(Design.string.back))
        }
    },
    actions = {
        // The box is on the page itself until there is a book.
        if (state.books?.none == false) {
            IconButton(on.onAdd) {
                Icon(painterResource(Design.drawable.ic_add), stringResource(R.string.kind_import))
            }
        }
        IconButton(on.to.onSearch) {
            Icon(painterResource(Design.drawable.ic_search), stringResource(R.string.discover_search))
        }
    },
    windowInsets = WindowInsets.statusBars,
    colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = AaruTheme.colors.paper)
)

@Composable
private fun ShelfRow(kind: MediaKind, shelf: KindShelf, sizes: CardSizes, to: KindPlaces) {
    val titles = remember(shelf) { shelf.first.map { ShelfTitle(it, kind) } }
    val taps = remember(to) { TitleTaps({ to.onOpen(it.id) }) }
    CardRow(
        stringResource(shelf.status.label(kind)),
        titles,
        { it.entry.id.toString() },
        more = stringResource(R.string.kind_see_all),
        onMore = { to.onLibrary(shelf.status) }
    ) { PosterCard(it, taps, Modifier.width(sizes.poster)) }
}

@Composable
private fun nothingWords(state: KindState): String = stringResource(
    when {
        state.kind == MediaKind.Music -> R.string.kind_nothing_music
        state.kind == MediaKind.Manga -> R.string.kind_nothing_manga
        state.books?.none == true -> R.string.kind_nothing_books_import
        else -> R.string.kind_nothing_books
    }
)

/** The server's rows, and whose they are. What is on the shelf stands also without them. */
private fun LazyListScope.outThere(state: KindState, sizes: CardSizes, on: KindCallbacks) {
    val rows = state.rows.rows.orEmpty()
    val problem = state.rows.problem
    if (rows.isNotEmpty()) {
        problem?.let { item("behind") { Behind(it, Modifier.padding(horizontal = AaruSpace.large)) } }
        items(rows, key = { it.id }) { CatalogRow(it, state.known, sizes, on.cards) }
        item("credit") { Credit(discoverProviders(rows), Modifier.padding(horizontal = AaruSpace.large)) }
    } else if (state.rows.loading) {
        item("loading") { Box(Modifier.fillMaxWidth(), Alignment.Center) { CircularProgressIndicator() } }
    } else if (problem != null) {
        item("failed") {
            Column(Modifier.padding(horizontal = AaruSpace.large)) {
                Muted(stringResource(R.string.today_failed_body), lines = Int.MAX_VALUE)
                TextButton(on.onRefresh) { Text(stringResource(Design.string.try_again)) }
            }
        }
    }
}
