package app.aaru.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Choice
import app.aaru.design.ChoiceStrip
import app.aaru.design.FilterField
import app.aaru.design.Muted
import app.aaru.design.OwlMessage
import app.aaru.design.R as Design
import app.aaru.design.label
import app.aaru.design.whole
import app.aaru.rules.MediaKind
import app.aaru.rules.NowTitles
import app.aaru.rules.statusTabs
import app.aaru.shelf.PosterCard
import app.aaru.shelf.TitleRow
import app.aaru.shelf.TitleTaps
import java.text.NumberFormat

/** The filter, what is in progress, and the titles, in one grid so only what shows is drawn. */
@Composable
internal fun LibraryShelf(
    state: LibraryState,
    words: TextFieldState,
    on: LibraryCallbacks,
    taps: TitleTaps,
    modifier: Modifier = Modifier
) {
    // A window this short has no room for a bar that stays.
    val pinned = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } >= TALL_ENOUGH
    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth
        LazyVerticalGrid(
            columns = if (state.showsRows) GridCells.Adaptive(ROW_WIDTH) else GridCells.Adaptive(posterWidth()),
            contentPadding = PaddingValues(horizontal = AaruSpace.large, vertical = AaruSpace.small),
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.large)
        ) {
            whole("filter") { FilterField(words, stringResource(R.string.library_filter)) }
            // What is typed looks for a title.
            if (words.text.isEmpty()) whole("lists") { ListsLine(state.lists, on.to.onLists) }
            whole("kinds") { KindStrip(state, on, Modifier.requiredWidth(wide)) }
            val statuses: @Composable () -> Unit = { StatusBar(state, on, Modifier.requiredWidth(wide)) }
            if (pinned) stickyHeader("statuses") { statuses() } else whole("statuses") { statuses() }

            when (val content = state.content) {
                is LibraryContent.Titles -> {
                    now(content.now, state, on, taps, wide)
                    items(content.titles, key = {
                        it.entry.id.toString()
                    }, contentType = { state.showsRows }) { title ->
                        if (state.showsRows) {
                            TitleRow(title, taps, Modifier.animateItem())
                        } else {
                            PosterCard(
                                title,
                                taps,
                                Modifier.animateItem().padding(top = AaruSpace.small, bottom = AaruSpace.medium)
                            )
                        }
                    }
                }

                else -> whole("nothing") { NothingMatches(state.filter, words, on) }
            }
        }
    }
}

private fun LazyGridScope.now(
    groups: List<NowTitles>,
    state: LibraryState,
    on: LibraryCallbacks,
    taps: TitleTaps,
    wide: Dp
) = groups.forEach { group ->
    whole("now ${group.group}") { NowSection(group, state, on, taps, wide) }
}

/** Posters widen with the text, so titles wrap rather than clip. */
@Composable
internal fun posterWidth(): Dp = (POSTER_WIDTH * LocalDensity.current.fontScale).coerceIn(POSTER_WIDTH, POSTER_WIDEST)

private val POSTER_WIDTH = 100.dp
private val POSTER_WIDEST = 160.dp
internal val ROW_WIDTH = 320.dp
private val TALL_ENOUGH = 480.dp

/** The way to the user's lists, with how many there are once that is known. */
@Composable
private fun ListsLine(count: Int?, onOpen: () -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .padding(vertical = AaruSpace.small)
        .clip(MaterialTheme.shapes.large)
        .background(AaruTheme.colors.surface)
        .clickable(role = Role.Button, onClick = onOpen)
        .heightIn(min = 48.dp)
        .padding(horizontal = AaruSpace.large),
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    Icon(painterResource(Design.drawable.ic_lists), contentDescription = null, tint = AaruTheme.colors.accent)
    Text(stringResource(R.string.library_lists), Modifier.weight(1f), fontWeight = FontWeight.Medium)
    count?.let { Muted(NumberFormat.getIntegerInstance(LocalLocale.current.platformLocale).format(it)) }
    Icon(painterResource(Design.drawable.ic_next), contentDescription = null, tint = AaruTheme.colors.muted)
}

@Composable
private fun KindStrip(state: LibraryState, on: LibraryCallbacks, modifier: Modifier) = ChoiceStrip(
    choices = kindChoices(MediaKind.entries),
    selected = state.filter.kind,
    onSelect = on.filter.onKind,
    label = stringResource(R.string.library_kinds),
    modifier = modifier
)

@Composable
internal fun kindChoices(kinds: List<MediaKind>): List<Choice<MediaKind?>> =
    listOf(Choice<MediaKind?>(null, stringResource(Design.string.kind_all))) +
        kinds.map { Choice(it, stringResource(it.label)) }

/** The statuses with their counts, and under them why what shows may be out of date. */
@Composable
private fun StatusBar(state: LibraryState, on: LibraryCallbacks, modifier: Modifier) {
    Column(
        modifier
            .background(AaruTheme.colors.paper)
            .padding(bottom = AaruSpace.xsmall)
    ) {
        ChoiceStrip(
            choices =
                listOf(
                    Choice<LibraryStatus?>(null, stringResource(Design.string.kind_all), state.counts.values.sum())
                ) +
                    statusTabs.map { Choice(it, stringResource(it.label(state.filter.kind)), state.counts[it] ?: 0) },
            selected = state.filter.status,
            onSelect = on.filter.onStatus,
            label = stringResource(R.string.library_statuses)
        )
        state.behind?.let { why ->
            Row(
                Modifier.padding(horizontal = AaruSpace.large),
                horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val offline = why == CallResult.Offline
                Icon(
                    painterResource(if (offline) Design.drawable.ic_offline else Design.drawable.ic_problem),
                    contentDescription = null,
                    Modifier.size(18.dp),
                    tint = AaruTheme.colors.muted
                )
                Muted(stringResource(if (offline) R.string.library_offline else R.string.library_not_updated))
            }
        }
    }
}

@Composable
private fun NothingMatches(filter: LibraryFilter, words: TextFieldState, on: LibraryCallbacks) {
    val typed = filter.words.trim()
    val title = if (typed.isEmpty()) {
        stringResource(R.string.library_no_match)
    } else {
        stringResource(R.string.library_no_results, typed)
    }
    val body = if (typed.isEmpty()) R.string.library_no_match_body else R.string.library_no_results_body
    OwlMessage(title, stringResource(body)) {
        TextButton({
            words.clearText()
            on.filter.onKind(null)
            on.filter.onStatus(null)
        }) { Text(stringResource(R.string.library_clear_filters)) }
    }
}

/** In place of the shelf, and it scrolls: large text fits, and a pull still refreshes. */
@Composable
internal fun Filling(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        content = content
    )
}
