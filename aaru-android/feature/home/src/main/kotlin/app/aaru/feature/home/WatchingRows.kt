package app.aaru.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.MediaType
import app.aaru.design.AaruAlpha
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.BETWEEN
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.R as Design
import app.aaru.design.SectionTitle
import app.aaru.design.episodeCode
import app.aaru.design.leftWords
import app.aaru.rules.NowGroup
import app.aaru.rules.WatchingList
import app.aaru.rules.WatchingRow
import app.aaru.rules.WatchingSection
import app.aaru.rules.canMarkWatched
import app.aaru.shelf.R as Shelf
import app.aaru.shelf.TitleTaps
import app.aaru.shelf.opens
import app.aaru.shelf.write
import java.util.UUID

/** What a phone's Home opens on (HOME-001): the titles being watched in short lists, and the backlog in one line. */
internal fun LazyListScope.watchingLists(lists: WatchingList, pending: Set<UUID>, on: HomeCallbacks) {
    lists.sections.forEach { section ->
        item(if (section.isAnime) "watching anime" else "watching shows") { Section(section, pending, on) }
    }
    if (lists.backlog > 0) {
        item("backlog") { Backlog(lists.backlog) { on.to.onGroup(NowGroup.Watching, null, true) } }
    }
}

@Composable
private fun Section(section: WatchingSection, pending: Set<UUID>, on: HomeCallbacks) {
    val title = stringResource(
        when {
            section.isAnime -> Design.string.kind_anime
            section.hasFilms -> R.string.watching_shows_films
            else -> R.string.watching_shows
        }
    )
    Column {
        FlowRow(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = AaruSpace.large),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            SectionTitle(title)
            if (section.hasMore) {
                val says = stringResource(R.string.watching_all_of, title)
                TextButton(
                    { on.to.onGroup(NowGroup.Watching, section.kind, false) },
                    Modifier.semantics { contentDescription = says }
                ) {
                    // With films the page behind it holds anime too, so no number would be right.
                    Text(
                        if (section.hasFilms) {
                            stringResource(R.string.watching_see_all)
                        } else {
                            stringResource(R.string.home_all, section.rows.size)
                        }
                    )
                }
            }
        }
        section.first.forEach { row -> TitleLine(row, row.item.entry.id in pending, on) }
    }
}

/** A tap opens the title, the check marks what is next, and holding offers to mark all of it. */
@Composable
private fun TitleLine(row: WatchingRow, pending: Boolean, on: HomeCallbacks) {
    val entry = row.item.entry
    var menu by remember { mutableStateOf(false) }
    val more = { _: LibraryEntry -> menu = true }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = AaruSpace.large, end = AaruSpace.small),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .opens(entry, TitleTaps({ on.to.onOpen(it.id) }, more.takeIf { entry.canMarkWatched }))
                    .heightIn(min = 72.dp)
                    .padding(vertical = AaruSpace.xsmall),
                horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Poster(
                    entry.title.posterUrl,
                    row.item.kind,
                    Modifier
                        .width(44.dp)
                        .alpha(if (row.isPlayable) 1f else AaruAlpha.half)
                )
                Words(row)
            }
            DropdownMenu(menu, { menu = false }) {
                val words = if (entry.title.type == MediaType.movie) {
                    Shelf.string.now_mark_watched
                } else {
                    Shelf.string.item_mark_show
                }
                DropdownMenuItem(
                    text = { Text(stringResource(words)) },
                    onClick = {
                        menu = false
                        on.marks.onWatched(entry)
                    },
                    enabled = !pending
                )
            }
        }
        if (row.isPlayable) Check(row, pending, on)
    }
}

/** A long name gives way; that it is new and how much is left never do. One that is up to date steps back. */
@Composable
private fun Words(row: WatchingRow) {
    val large = LocalDensity.current.fontScale > LARGE_TEXT
    val line = lineWords(row)
    val left = row.left?.let { leftWords(it) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
            Text(
                row.item.entry.title.title,
                Modifier
                    .weight(1f, fill = false)
                    .alignByBaseline(),
                color = if (row.isPlayable) AaruTheme.colors.ink else AaruTheme.colors.muted,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = if (large) 3 else 1,
                overflow = TextOverflow.Ellipsis
            )
            if (row.isNew) {
                Text(
                    stringResource(R.string.watching_new),
                    Modifier.alignByBaseline(),
                    color = AaruTheme.colors.accent,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (large) {
            Muted(listOfNotNull(line, left).joinToString(BETWEEN), lines = Int.MAX_VALUE)
        } else {
            Row {
                Muted(line, Modifier.weight(1f, fill = false), lines = 1)
                left?.let { Muted(BETWEEN + it, lines = 1) }
            }
        }
    }
}

/** The next episode, of the rewatch when one is open, or a film watched. */
@Composable
private fun Check(row: WatchingRow, pending: Boolean, on: HomeCallbacks) {
    val title = row.item.entry.title.title
    val step = row.item.steps.first().write ?: return
    val says = row.item.next?.let { stringResource(R.string.tonight_mark_of, title, episodeCode(it)) }
        ?: stringResource(R.string.watching_mark, title)
    IconButton({ on.onStep(row.item, step) }, enabled = !pending) {
        Icon(
            painterResource(Design.drawable.ic_check_circle),
            says,
            tint = if (pending) AaruTheme.colors.muted else AaruTheme.colors.accent
        )
    }
}

@Composable
private fun Backlog(count: Int, onOpen: () -> Unit) {
    val says = stringResource(R.string.watching_backlog_opens)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = says, role = Role.Button, onClick = onOpen)
            .heightIn(min = 48.dp)
            .padding(horizontal = AaruSpace.large),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(Design.drawable.ic_inbox), contentDescription = null, tint = AaruTheme.colors.muted)
        Muted(stringResource(R.string.watching_backlog, count))
    }
}

private const val LARGE_TEXT = 1.5f
