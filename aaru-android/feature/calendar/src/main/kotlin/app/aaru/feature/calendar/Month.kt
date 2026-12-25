package app.aaru.feature.calendar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.rules.CalendarLook
import app.aaru.rules.CalendarView
import app.aaru.rules.key
import app.aaru.rules.monthGrid
import java.time.LocalDate

/** The grid, and under it the agenda. A tapped day opens over them. */
@Composable
internal fun PhoneMonth(state: CalendarState, look: CalendarLook, on: CalendarCallbacks) {
    var opened by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = AaruSpace.section)) {
        item("month") { MonthSwitcher(state.place.month, on.onMove) }
        item("grid") {
            MonthDays(
                state,
                DaySize(68.dp, 20.dp, posters = 2),
                onDay = {
                    on.onMove(Move.Select(CalendarView.Month, it))
                    if (state.on(it).isNotEmpty()) opened = it
                }
            )
        }
        agenda(state, look, on)
    }
    opened?.let { DaySheet(it, state, on) { opened = null } }
}

/** The agenda has a side of its own, and a tapped day moves it. */
@Composable
internal fun WideMonth(state: CalendarState, look: CalendarLook, on: CalendarCallbacks) = Row(Modifier.fillMaxSize()) {
    BoxWithConstraints(Modifier.weight(1f)) {
        val rows = monthGrid(state.place.month).days.size / DAYS
        // The names of the days and of the month take the rest.
        val height = maxOf(84.dp, (maxHeight - 88.dp) / rows)
        Column(Modifier.verticalScroll(rememberScrollState())) {
            MonthSwitcher(state.place.month, on.onMove)
            MonthDays(
                state,
                DaySize(height, 28.dp, posters = 3),
                onDay = { on.onMove(Move.Select(CalendarView.Month, it)) }
            )
        }
    }
    VerticalDivider(color = AaruTheme.colors.line)
    LazyColumn(
        Modifier
            .width(330.dp)
            .fillMaxHeight(),
        contentPadding = PaddingValues(bottom = AaruSpace.section)
    ) { agenda(state, look, on) }
}

private const val DAYS = 7

/** From the selected day to the end of the grid, or all of the grid by channel. */
private fun LazyListScope.agenda(state: CalendarState, look: CalendarLook, on: CalendarCallbacks) {
    val grid = monthGrid(state.place.month)
    when (val standing = state.standing(grid)) {
        Standing.Loading -> item("loading") {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(AaruSpace.xxlarge),
                Alignment.Center
            ) { CircularProgressIndicator() }
        }

        is Standing.Failed -> item("failed") { NotLoaded(standing, on) }

        is Standing.Empty -> item("empty") { EmptyMonth(standing.filtered, on) }

        Standing.Full -> if (look.byChannel) {
            channels(state.inside(grid), state, on)
        } else {
            val days = grid.days.filter { it >= state.place.day && state.on(it).isNotEmpty() }
            days.forEach { agendaDay(it, state, on) }
            if (days.isEmpty()) item("rest") { EmptyRest(look.filter.isActive, on) }
        }
    }
}

private fun LazyListScope.agendaDay(day: LocalDate, state: CalendarState, on: CalendarCallbacks) {
    stickyHeader("day $day", contentType = "heading") { Heading(dayHeading(day, day == state.today)) }
    items(state.on(day), { it.key.toString() }, { "airing" }) { AiringRow(it, state, on) }
}

@Composable
private fun EmptyMonth(filtered: Boolean, on: CalendarCallbacks) = if (filtered) {
    EmptyPart(
        stringResource(R.string.calendar_filtered_month),
        action = stringResource(R.string.calendar_clear),
        onAction = on.onClearFilters
    )
} else {
    EmptyPart(
        stringResource(R.string.calendar_empty_month),
        action = stringResource(R.string.calendar_search),
        onAction = on.to.onSearch
    )
}

@Composable
private fun EmptyRest(isFiltered: Boolean, on: CalendarCallbacks) = if (isFiltered) {
    EmptyPart(
        stringResource(R.string.calendar_rest_filtered),
        action = stringResource(R.string.calendar_clear),
        onAction = on.onClearFilters
    )
} else {
    EmptyPart(stringResource(R.string.calendar_rest_empty))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaySheet(day: LocalDate, state: CalendarState, on: CalendarCallbacks, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = AaruTheme.colors.paper) {
        LazyColumn(contentPadding = PaddingValues(bottom = AaruSpace.xlarge)) { agendaDay(day, state, on) }
    }
}
