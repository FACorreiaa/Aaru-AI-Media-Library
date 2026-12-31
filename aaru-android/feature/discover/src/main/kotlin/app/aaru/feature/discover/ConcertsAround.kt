package app.aaru.feature.discover

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Choice
import app.aaru.design.ChoiceStrip
import app.aaru.design.Face
import app.aaru.design.FilterField
import app.aaru.design.LoadFailed
import app.aaru.design.Muted
import app.aaru.design.OwlMessage
import app.aaru.design.R as Design
import app.aaru.rules.ConcertRadius
import java.time.LocalDate

/** Concerts around the saved city or the user, or one artist's (MUS-010). */
internal fun LazyListScope.around(
    state: ConcertsState,
    words: TextFieldState,
    today: LocalDate,
    on: ConcertCallbacks
) {
    item("around") { AroundTitle(state, on) }
    item("search") {
        val focus = LocalFocusManager.current
        FilterField(
            words,
            stringResource(R.string.concerts_search),
            clear = stringResource(R.string.concerts_search_clear)
        ) {
            focus.clearFocus()
            on.onSearch()
        }
    }
    val picks = state.picks
    if (picks != null) {
        whichOne(picks, on)
    } else {
        if (state.search.artist != null) item("where") { Where(state, on) }
        val list = state.list
        if (list != ConcertList.NoPlace && !state.search.isAnywhere) item("radius") { Radius(state, on) }
        when (list) {
            ConcertList.Loading -> item("loading") {
                ConcertsLoading(4, stringResource(R.string.concerts_loading))
            }

            ConcertList.NoPlace -> item("no-place") { NoPlace(state.locating, on) }

            ConcertList.Failed -> item("failed") {
                LoadFailed(
                    stringResource(R.string.concerts_failed_title),
                    stringResource(R.string.concerts_failed_body),
                    on.onRetry
                )
            }

            is ConcertList.Listed -> listed(list, state, today, on)
        }
    }
}

/** "Near Lisboa", which opens the picker, and the way to the user's own place or back. */
@Composable
private fun AroundTitle(state: ConcertsState, on: ConcertCallbacks) = FlowRow(
    Modifier.fillMaxWidth().padding(top = AaruSpace.medium),
    horizontalArrangement = Arrangement.SpaceBetween,
    itemVerticalAlignment = Alignment.CenterVertically
) {
    val says = stringResource(R.string.concerts_choose_hint)
    Row(
        Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClickLabel = says, role = Role.Button, onClick = on.onCity)
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.xsmall),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            titleWords(state),
            Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Icon(painterResource(Design.drawable.ic_down), contentDescription = null, tint = AaruTheme.colors.muted)
    }
    val saved = state.place
    if (state.search.point != null && saved != null) {
        TextButton(on.onSavedPlace) { Text(stringResource(R.string.concerts_use_place, saved.name)) }
    } else if (state.list != ConcertList.NoPlace) {
        TextButton(on.onMyLocation, enabled = !state.locating) { Text(locationWords(state.locating)) }
    }
}

@Composable
private fun locationWords(locating: Boolean) =
    stringResource(if (locating) R.string.concerts_locating else R.string.concerts_my_location)

/** "Near Lisboa", "Near you", "Radiohead near Lisboa", "Radiohead anywhere". */
@Composable
private fun titleWords(state: ConcertsState): String {
    val artist = state.search.artist?.name ?: return nearWords(state)
    val city = state.city
    return when {
        state.search.isAnywhere -> stringResource(R.string.concerts_artist_anywhere, artist)
        city != null -> stringResource(R.string.concerts_artist_near, artist, city)
        else -> stringResource(R.string.concerts_artist_near_you, artist)
    }
}

@Composable
private fun nearWords(state: ConcertsState): String =
    state.city?.let { stringResource(R.string.concerts_near, it) } ?: stringResource(R.string.concerts_near_you)

/** The city the list is around. None while it is around the user. */
private val ConcertsState.city: String? get() = place?.name.takeIf { search.point == null }

@Composable
private fun Where(state: ConcertsState, on: ConcertCallbacks) = ChoiceStrip(
    listOf(Choice(false, nearWords(state)), Choice(true, stringResource(R.string.concerts_anywhere))),
    state.search.anywhere,
    on.onAnywhere,
    stringResource(R.string.concerts_where),
    inset = 0.dp
)

@Composable
private fun Radius(state: ConcertsState, on: ConcertCallbacks) = ChoiceStrip(
    ConcertRadius.entries.map { Choice(it, radiusWords(it)) },
    state.search.radius,
    on.onRadius,
    stringResource(R.string.concerts_radius_label),
    inset = 0.dp
)

@Composable
private fun NoPlace(locating: Boolean, on: ConcertCallbacks) = OwlMessage(
    stringResource(R.string.concerts_no_place_title),
    stringResource(R.string.concerts_no_place_body)
) {
    Button(on.onCity) { Text(stringResource(R.string.concerts_choose)) }
    OutlinedButton(on.onMyLocation, enabled = !locating) { Text(locationWords(locating)) }
}

private fun LazyListScope.listed(
    list: ConcertList.Listed,
    state: ConcertsState,
    today: LocalDate,
    on: ConcertCallbacks
) {
    if (list.silent) {
        item("silent") {
            LoadFailed(
                stringResource(R.string.concerts_silent_title),
                stringResource(R.string.concerts_silent_body),
                on.onRetry
            )
        }
        return
    }
    if (list.concerts.isEmpty()) item("nothing") { NothingOn(state, on) }
    items(list.concerts, { it.id }) { ConcertRow(it, today, on.onTickets) }
    if (list.hasMore) {
        item("more") {
            Box(Modifier.fillMaxWidth(), Alignment.Center) {
                OutlinedButton(on.onMore, enabled = !list.loadingMore) {
                    Text(stringResource(if (list.loadingMore) R.string.season_loading_more else R.string.season_more))
                }
            }
        }
    }
}

/** Nothing is listed, and what to try next. */
@Composable
private fun NothingOn(state: ConcertsState, on: ConcertCallbacks) {
    val radius = radiusWords(state.search.radius)
    val artist = state.search.artist?.name
    when {
        artist == null -> OwlMessage(
            stringResource(R.string.concerts_none, radius),
            stringResource(
                if (state.search.radius == ConcertRadius.Far) {
                    R.string.concerts_none_body
                } else {
                    R.string.concerts_none_wider
                }
            )
        )

        state.search.anywhere -> OwlMessage(
            stringResource(R.string.concerts_none_anywhere, artist),
            stringResource(R.string.concerts_none_anywhere_body)
        )

        else -> OwlMessage(
            stringResource(R.string.concerts_none_of, artist, radius),
            stringResource(R.string.concerts_none_of_body)
        ) {
            OutlinedButton({ on.onAnywhere(true) }) { Text(stringResource(R.string.concerts_try_anywhere)) }
        }
    }
}

/** Who the typed name may be, then everything with the name in it: festivals, and bills that name no act. */
private fun LazyListScope.whichOne(picks: Picks, on: ConcertCallbacks) {
    val performers = picks.performers
    if (performers == null) {
        item("looking") { ConcertsLoading(3, stringResource(R.string.concerts_looking)) }
        return
    }
    item("which") {
        Column {
            Muted(stringResource(R.string.concerts_which), Modifier.semantics { heading() })
            performers.forEach { performer ->
                PickRow({ on.onPick(performer) }) {
                    Face(performer.name, performer.imageUrl, Modifier.size(FACE))
                    Text(performer.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            PickRow({ on.onPickAll(picks.name) }) {
                Box(Modifier.size(FACE), Alignment.Center) {
                    Icon(
                        painterResource(Design.drawable.ic_search),
                        contentDescription = null,
                        tint = AaruTheme.colors.muted
                    )
                }
                Muted(stringResource(R.string.concerts_pick_all, picks.name))
            }
        }
    }
}

@Composable
private fun PickRow(onClick: () -> Unit, content: @Composable () -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 56.dp)
        .padding(vertical = AaruSpace.small),
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
    verticalAlignment = Alignment.CenterVertically
) { content() }

private val FACE = 40.dp
