package app.aaru.feature.title

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.TitleDetail
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.AddToListItem
import app.aaru.design.AskAaruButton
import app.aaru.design.BETWEEN
import app.aaru.design.CompactButton
import app.aaru.design.CompactOutlineButton
import app.aaru.design.LoadFailed
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.R as Design
import app.aaru.design.ToastHost
import app.aaru.design.label
import app.aaru.rules.MediaKind
import app.aaru.rules.addableStatuses
import app.aaru.rules.isSpecials
import java.util.UUID

/** What a title is, before it is in the library. Nothing is written until it is added. */
@Composable
internal fun CatalogScreen(
    page: CatalogPage,
    toasts: SnackbarHostState,
    on: CatalogCallbacks,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier,
        topBar = { CatalogBar(page.title?.id, on.onBack) },
        snackbarHost = { ToastHost(toasts) },
        contentWindowInsets = WindowInsets()
    ) { inside ->
        Box(
            Modifier
                .padding(inside)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                Modifier
                    .widthIn(max = 680.dp)
                    .padding(
                        start = AaruSpace.large,
                        end = AaruSpace.large,
                        top = AaruSpace.small,
                        bottom = AaruSpace.xxlarge
                    ),
                verticalArrangement = Arrangement.spacedBy(AaruSpace.large)
            ) {
                Header(page)
                AddRow(page, on.onAdd, on.onList)
                Rest(page, on.onRetry)
                page.related?.let { RelatedPanel(it, on.related) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogBar(title: UUID?, onBack: () -> Unit) {
    TopAppBar(
        title = {},
        navigationIcon = {
            IconButton(onBack) { Icon(painterResource(Design.drawable.ic_back), stringResource(Design.string.back)) }
        },
        actions = { AskAaruButton("title", title) },
        windowInsets = WindowInsets.statusBars,
        colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = AaruTheme.colors.paper)
    )
}

@Composable
private fun Header(page: CatalogPage) {
    val hit = page.hit
    val title = page.title
    val byline = title?.byline ?: hit.byline
    val posterUrl = title?.posterUrl ?: hit.posterUrl
    val name = title?.title ?: hit.title
    val year = title?.year ?: hit.year
    if (page.kind == MediaKind.Music) {
        AlbumHeader(Album(name, posterUrl, byline, year, title?.genres.orEmpty()))
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(AaruSpace.large)) {
        Poster(
            posterUrl,
            page.kind,
            Modifier
                .width(120.dp)
                .border(1.dp, AaruTheme.colors.line, MaterialTheme.shapes.medium)
        )
        Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
            Name(name)
            (title?.originalTitle ?: hit.originalTitle)?.takeIf { it != name }?.let { Muted(it) }
            Muted(metaWords(year, page.kind, title), lines = 4)
            byline?.let { Muted(it) }
            title?.let { seasonWords(it) }?.let { Muted(it) }
        }
    }
}

/** "4 seasons · 39 episodes", without the specials. */
@Composable
private fun seasonWords(title: TitleDetail): String? {
    val seasons = title.seasons.orEmpty().filterNot { it.isSpecials }
    if (seasons.isEmpty()) return null
    val episodes = seasons.sumOf { it.episodes.size }
    return pluralStringResource(R.plurals.seasons, seasons.size, seasons.size) + BETWEEN +
        pluralStringResource(R.plurals.episodes, episodes, episodes)
}

/** One tap plans it. The other statuses, and a list, are one more tap away. */
@Composable
private fun AddRow(page: CatalogPage, onAdd: (LibraryStatus) -> Unit, onList: () -> Unit) {
    var chooses by remember { mutableStateOf(false) }
    val from = if (page.kind == MediaKind.Music) Alignment.CenterHorizontally else Alignment.Start
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium, from),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.small)
    ) {
        val planned = stringResource(LibraryStatus.wishlist.label(page.kind))
        val says = stringResource(R.string.catalog_add, planned)
        val busy = stringResource(Design.string.working)
        CompactButton(
            { onAdd(LibraryStatus.wishlist) },
            Modifier.semantics {
                contentDescription = says
                if (page.adding) stateDescription = busy
            },
            enabled = !page.adding
        ) {
            if (page.adding) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Icon(painterResource(Design.drawable.ic_add), contentDescription = null, Modifier.size(20.dp))
            }
            Text(planned, Modifier.padding(start = AaruSpace.small))
        }
        Box {
            CompactOutlineButton({ chooses = true }, enabled = !page.adding) {
                Text(stringResource(R.string.catalog_add_other))
                Icon(painterResource(Design.drawable.ic_expand), contentDescription = null)
            }
            DropdownMenu(chooses, { chooses = false }) {
                (addableStatuses - LibraryStatus.wishlist).forEach { status ->
                    DropdownMenuItem(
                        text = { Text(stringResource(status.label(page.kind))) },
                        onClick = {
                            chooses = false
                            onAdd(status)
                        }
                    )
                }
                AddToListItem {
                    chooses = false
                    onList()
                }
            }
        }
    }
}

@Composable
private fun Rest(page: CatalogPage, onRetry: () -> Unit) {
    val title = page.title
    when {
        title != null -> {
            title.synopsis?.takeIf { it.isNotBlank() }?.let { AboutPanel(it) }
            if (page.kind == MediaKind.Music) TracklistPanel(title.tracks, loading = false)
        }

        page.failed != null -> LoadFailed(stringResource(R.string.title_missing), words(page.failed), onRetry)

        else -> Box(
            Modifier
                .fillMaxWidth()
                .padding(AaruSpace.section),
            contentAlignment = Alignment.Center
        ) { CircularProgressIndicator() }
    }
}
