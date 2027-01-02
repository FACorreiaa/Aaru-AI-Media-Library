package app.aaru.feature.title

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.Episode
import app.aaru.api.generated.models.Season
import app.aaru.design.AaruAlpha
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Backdrop
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.SectionTitle
import app.aaru.design.whole
import app.aaru.rules.isSpecials
import app.aaru.rules.ref

/**
 * Each season as a map with one cell an episode, and under it, when opened, the episodes by name. The
 * cells are the grid's own, so a season of hundreds draws only what shows.
 */
internal fun LazyGridScope.seasons(
    room: TitleContent.Room,
    seasons: List<Season>,
    view: SeasonsView,
    on: EpisodeCallbacks
) {
    whole("episodes") { SectionTitle(stringResource(R.string.episodes), Modifier.padding(top = AaruSpace.medium)) }
    seasons.forEach { season ->
        val number = season.number
        whole("season $number") {
            SeasonHeader(room, season, number in view.open, { view.onOpen(number) }, on.onSeason)
        }
        items(season.episodes, key = { "cell $number ${it.number}" }, contentType = { "cell" }) { episode ->
            EpisodeCell(room, episode, { on.onTick(episode.ref) }, { view.onEpisode(episode.ref) })
        }
        if (number in view.open) {
            items(
                season.episodes,
                key = { "row $number ${it.number}" },
                span = { GridItemSpan(maxLineSpan) },
                contentType = { "row" }
            ) { episode ->
                EpisodeRow(room, episode, { on.onTick(episode.ref) }, { view.onEpisode(episode.ref) })
            }
        }
    }
}

@Composable
internal fun seasonName(number: Int): String =
    if (number == 0) stringResource(R.string.specials) else stringResource(R.string.season, number)

@Composable
private fun SeasonHeader(
    room: TitleContent.Room,
    season: Season,
    open: Boolean,
    onOpen: () -> Unit,
    onMark: (Int) -> Unit
) {
    val name = seasonName(season.number)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = AaruSpace.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FlowRow(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            PanelTitle(name)
            Muted(
                stringResource(
                    R.string.season_count,
                    season.episodes.count { it.ref in room.watched },
                    season.episodes.size
                )
            )
        }
        if (room.left(season).isNotEmpty()) {
            val words = stringResource(if (room.run == null) R.string.season_mark else R.string.season_mark_again)
            val spoken = stringResource(R.string.season_mark_description, words, name)
            TextButton({ onMark(season.number) }, Modifier.semantics { contentDescription = spoken }) { Text(words) }
        }
        IconButton(onOpen) {
            Icon(
                painterResource(Design.drawable.ic_expand),
                stringResource(if (open) R.string.season_hide else R.string.season_show, name),
                Modifier.rotate(if (open) 180f else 0f)
            )
        }
    }
}

private enum class Heat { Watched, Next, Aired, NotAired }

private fun TitleContent.Room.heat(episode: Episode): Heat = when {
    episode.ref in watched -> Heat.Watched
    episode.ref == next -> Heat.Next
    hasAired(episode) -> Heat.Aired
    else -> Heat.NotAired
}

@Composable
private fun words(heat: Heat): String = stringResource(
    when (heat) {
        Heat.Watched -> R.string.episode_watched
        Heat.Next -> R.string.episode_next
        Heat.Aired -> R.string.episode_not_watched
        Heat.NotAired -> R.string.episode_not_aired
    }
)

/** A tap ticks it, and a long press shows it up close. One that has not aired has nothing to tick, so a tap shows it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EpisodeCell(room: TitleContent.Room, episode: Episode, onTick: () -> Unit, onDetails: () -> Unit) {
    val heat = room.heat(episode)
    val colors = AaruTheme.colors
    val shape = MaterialTheme.shapes.small
    val spoken = listOfNotNull(
        seasonName(episode.season),
        stringResource(R.string.episode, episode.number),
        episode.name
    ).joinToString()
    val state = words(heat)
    val details = stringResource(R.string.episode_details)
    val can = room.canTick(episode)
    val act = if (room.run == null) R.string.season_mark else R.string.season_mark_again
    val look = when (heat) {
        Heat.Watched -> Modifier.background(colors.accent)
        Heat.Next -> Modifier.background(colors.paper).border(2.dp, colors.accent, shape)
        Heat.Aired -> Modifier.background(colors.muted.copy(alpha = AaruAlpha.wash))
        Heat.NotAired -> Modifier.border(1.dp, colors.line, shape)
    }
    Box(
        Modifier
            .aspectRatio(1f)
            .alpha(if (room.isTicking(episode.ref)) AaruAlpha.half else 1f)
            .clip(shape)
            .then(look)
            .combinedClickable(
                onClickLabel = if (can && heat != Heat.Watched) stringResource(act) else details.takeUnless { can },
                role = if (can) Role.Checkbox else Role.Button,
                onLongClickLabel = details,
                onLongClick = onDetails,
                onClick = if (can) onTick else onDetails
            )
            .semantics {
                contentDescription = spoken
                stateDescription = state
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            episode.number.toString(),
            Modifier.clearAndSetSemantics { },
            color = when (heat) {
                Heat.Watched -> colors.onAccent
                Heat.Next, Heat.Aired -> colors.ink
                Heat.NotAired -> colors.muted
            },
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1
        )
    }
}

/** The tick ticks; the rest of the row shows the episode up close. */
@Composable
private fun EpisodeRow(room: TitleContent.Room, episode: Episode, onTick: () -> Unit, onDetails: () -> Unit) {
    val name = episodeName(episode)
    val watched = episode.ref in room.watched
    val can = room.canTick(episode)
    val state = words(room.heat(episode))
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconToggleButton(watched, { onTick() }, enabled = can && !room.isTicking(episode.ref)) {
            Icon(
                painterResource(if (watched) Design.drawable.ic_check_circle else Design.drawable.ic_circle),
                name,
                Modifier.semantics { stateDescription = state },
                tint = when {
                    !can -> AaruTheme.colors.lineStrong
                    watched -> AaruTheme.colors.accent
                    else -> AaruTheme.colors.muted
                }
            )
        }
        Row(
            Modifier
                .weight(1f)
                .clip(MaterialTheme.shapes.small)
                .clickable(onClickLabel = stringResource(R.string.episode_details), onClick = onDetails)
                .padding(vertical = AaruSpace.small),
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Still(episode.stillUrl, 80.dp)
            Column {
                Text(stringResource(R.string.episode_named, episode.number, name), fontWeight = FontWeight.Medium)
                episode.airsAt?.let { at ->
                    val locale = LocalLocale.current.platformLocale
                    val aired = room.hasAired(episode)
                    val day = day(at, room.now.zone, locale, episode.airTimeKnown, withTime = !aired)
                    Muted(if (aired) day else stringResource(R.string.episode_airs, day))
                }
                episode.overview?.takeIf { it.isNotBlank() }?.let { Muted(it) }
            }
        }
    }
}

@Composable
internal fun episodeName(episode: Episode): String = episode.name ?: stringResource(R.string.episode, episode.number)

@Composable
private fun Still(url: String?, width: Dp) {
    if (url == null) return
    Backdrop(
        url,
        Modifier
            .width(width)
            .clip(MaterialTheme.shapes.extraSmall)
    )
}
