package app.aaru.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.SectionTitle
import app.aaru.design.whole
import app.aaru.rules.CalendarLook
import app.aaru.rules.CalendarView
import app.aaru.rules.DaySpan
import app.aaru.rules.key
import app.aaru.rules.weekFrom
import java.time.LocalDate
import kotlinx.coroutines.flow.drop

/** A page is a day, counted from the start of 1970: every day a calendar will be opened on has one. */
private const val PAGES = 60_000

/** A phone's week: the seven days, and one of them at a time. A swipe goes on past either end. */
@Composable
internal fun DayPager(state: CalendarState, look: CalendarLook, on: CalendarCallbacks) {
    val place by rememberUpdatedState(state.place)
    val pager = rememberPagerState(state.place.day.toEpochDay().toInt()) { PAGES }
    LaunchedEffect(pager, state.place.jumps) {
        val page = place.day.toEpochDay().toInt()
        if (pager.currentPage != page) pager.scrollToPage(page)
    }
    LaunchedEffect(pager, on) {
        snapshotFlow { pager.settledPage }.drop(1).collect {
            val day = LocalDate.ofEpochDay(it.toLong())
            if (day != place.day) on.onMove(Move.Swipe(day))
        }
    }
    Column(Modifier.fillMaxSize()) {
        DayStrip(state) { on.onMove(Move.Select(CalendarView.Week, it)) }
        HorizontalPager(
            pager,
            Modifier.weight(1f),
            key = { it }
        ) { page -> DayPage(LocalDate.ofEpochDay(page.toLong()), state, look, on) }
    }
}

@Composable
private fun DayStrip(state: CalendarState, onDay: (LocalDate) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = AaruSpace.small)
            .selectableGroup()
    ) {
        weekFrom(state.place.week).days.forEach { day ->
            StripDay(day, state, Modifier.weight(1f)) { onDay(day) }
        }
    }
}

@Composable
private fun StripDay(day: LocalDate, state: CalendarState, modifier: Modifier, onClick: () -> Unit) {
    val colors = AaruTheme.colors
    val isSelected = day == state.place.day
    val isToday = day == state.today
    val count = state.on(day).size
    val words = dayInFull(day, isToday, count)
    val color = when {
        isSelected -> colors.paper
        isToday -> colors.accent
        else -> colors.ink
    }
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(if (isSelected) colors.ink else colors.paper)
            .selectable(isSelected, role = Role.Tab, onClick = onClick)
            .padding(vertical = AaruSpace.small)
            .clearAndSetSemantics {
                contentDescription = words
                selected = isSelected
                role = Role.Tab
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            weekdayWords(day),
            color = if (isSelected) colors.paper else colors.muted,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            softWrap = false
        )
        Text(
            day.dayOfMonth.toString(),
            color = color,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(if (count == 0) colors.ink.copy(alpha = 0f) else color)
        )
    }
}

@Composable
private fun DayPage(day: LocalDate, state: CalendarState, look: CalendarLook, on: CalendarCallbacks) {
    val entries = state.on(day)
    val heading = dayHeading(day, day == state.today)
    state.standing(DaySpan(day, day)).Page(on, empty = { EmptyDay(day, it, state, on) }) {
        if (look.byChannel) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = AaruSpace.section)) {
                channels(entries, state, on)
            }
        } else {
            LazyVerticalGrid(
                GridCells.Adaptive(280.dp),
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = AaruSpace.large,
                    end = AaruSpace.large,
                    bottom = AaruSpace.section
                ),
                horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
                verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)
            ) {
                whole("heading") {
                    SectionTitle(heading, Modifier.padding(top = AaruSpace.medium))
                }
                items(entries, { it.key.toString() }, contentType = { "airing" }) { AiringCard(it, state, on) }
            }
        }
    }
}

/** A day with nothing, in a week that has nothing, says so of the week. */
@Composable
private fun EmptyDay(day: LocalDate, filtered: Boolean, state: CalendarState, on: CalendarCallbacks) {
    val week = weekFrom(state.place.week)
    val ofWeek = if (day in week) state.standing(week) else null
    when {
        ofWeek is Standing.Empty -> EmptyWeek(ofWeek.filtered, on)

        filtered -> EmptyPart(
            stringResource(R.string.calendar_filtered_day),
            action = stringResource(R.string.calendar_clear),
            onAction = on.onClearFilters
        )

        else -> EmptyPart(stringResource(R.string.calendar_empty_day))
    }
}
