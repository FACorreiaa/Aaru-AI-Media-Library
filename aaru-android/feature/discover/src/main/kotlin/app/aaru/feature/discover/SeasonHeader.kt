package app.aaru.feature.discover

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruTheme
import app.aaru.design.BETWEEN
import app.aaru.design.R as Design
import app.aaru.design.dayWords
import app.aaru.design.numeral
import app.aaru.rules.Season
import app.aaru.rules.SeasonKind
import app.aaru.rules.SeasonOfYear
import java.time.YearMonth
import kotlin.math.abs

/** The season's name between the steps to the ones beside it. A swipe across it steps too. */
@Composable
internal fun SeasonHeader(state: SeasonsState, onStep: (Int) -> Unit) {
    val step by rememberUpdatedState(onStep)
    Row(
        Modifier
            .fillMaxWidth()
            .wrapContentWidth()
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .pointerInput(Unit) {
                var moved = 0f
                detectHorizontalDragGestures(
                    onDragStart = { moved = 0f },
                    onDragEnd = { if (abs(moved) > FAR.toPx()) step(if (moved < 0) 1 else -1) }
                ) { _, by -> moved += by }
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Step(state, -1, onStep)
        AnimatedContent(
            state.season to state.listing.total?.let { totalWords(state.kind, it) },
            Modifier.weight(1f),
            transitionSpec = {
                val way = compareValues(targetState.first.order, initialState.first.order)
                val comes = if (way == 0) fadeIn() else fadeIn() + slideInHorizontally { way * it / 2 }
                val goes = if (way == 0) fadeOut() else fadeOut() + slideOutHorizontally { -way * it / 2 }
                comes togetherWith goes
            },
            label = "season"
        ) { (season, total) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    seasonWords(season),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    listOfNotNull(monthWords(season), total).joinToString(BETWEEN),
                    color = AaruTheme.colors.muted,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
        }
        Step(state, 1, onStep)
    }
}

/** To the season before or after, whose name it says. */
@Composable
private fun Step(state: SeasonsState, by: Int, onStep: (Int) -> Unit) {
    val name = seasonWords(state.season.shifted(by))
    OutlinedIconButton({ onStep(by) }, enabled = state.beside(by) != null) {
        Icon(
            painterResource(if (by < 0) Design.drawable.ic_previous else Design.drawable.ic_next),
            stringResource(if (by < 0) R.string.season_previous else R.string.season_next, name)
        )
    }
}

private val SeasonOfYear.order: Int get() = year * Season.entries.size + season.ordinal

/** "Fall 2026", the year never grouped. */
@Composable
@ReadOnlyComposable
internal fun seasonWords(season: SeasonOfYear): String = stringResource(
    when (season.season) {
        Season.Winter -> R.string.season_winter
        Season.Spring -> R.string.season_spring
        Season.Summer -> R.string.season_summer
        Season.Fall -> R.string.season_fall
    },
    season.year.toString()
)

/** "Oct – Dec". */
@Composable
@ReadOnlyComposable
private fun monthWords(season: SeasonOfYear): String {
    val (first, last) = listOf(season.season.first, season.season.last).map { YearMonth.of(season.year, it) }
    return stringResource(R.string.season_months, dayWords(first, "LLL"), dayWords(last, "LLL"))
}

@Composable
@ReadOnlyComposable
internal fun kindWords(kind: SeasonKind): String = stringResource(
    when (kind) {
        SeasonKind.Anime -> R.string.season_kind_anime
        SeasonKind.NewShows -> R.string.season_kind_new
        SeasonKind.Returning -> R.string.season_kind_returning
        SeasonKind.Films -> R.string.season_kind_films
    }
)

/** "84 anime", "1 new show", "9,870 films". */
@Composable
@ReadOnlyComposable
private fun totalWords(kind: SeasonKind, total: Int): String = pluralStringResource(
    when (kind) {
        SeasonKind.Anime -> R.plurals.season_count_anime
        SeasonKind.NewShows -> R.plurals.season_count_new
        SeasonKind.Returning -> R.plurals.season_count_returning
        SeasonKind.Films -> R.plurals.season_count_films
    },
    total,
    numeral(total)
)

/** How far a swipe goes before it is one. */
private val FAR = 48.dp
