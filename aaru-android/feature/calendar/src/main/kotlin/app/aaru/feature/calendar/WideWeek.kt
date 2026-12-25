package app.aaru.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruAlpha
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.rules.CalendarLook
import app.aaru.rules.key
import app.aaru.rules.weekFrom
import java.time.LocalDate

/** The narrowest a day can be and still name what airs. */
private val COLUMN = 128.dp

/** Seven days side by side, or what they air by channel. */
@Composable
internal fun WideWeek(state: CalendarState, look: CalendarLook, on: CalendarCallbacks) {
    val week = weekFrom(state.place.week)
    state.standing(week).Page(on, empty = { EmptyWeek(it, on) }) {
        if (look.byChannel) {
            Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
                LazyColumn(
                    Modifier.widthIn(max = 720.dp),
                    contentPadding = PaddingValues(bottom = AaruSpace.section)
                ) { channels(state.inside(week), state, on) }
            }
        } else {
            Columns(week.days, state, on)
        }
    }
}

/** The headings stay while the days scroll under them. */
@Composable
private fun Columns(days: List<LocalDate>, state: CalendarState, on: CalendarCallbacks) =
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxOf(COLUMN, (maxWidth - AaruSpace.large * 2) / days.size)
        Column(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = AaruSpace.large)
        ) {
            Row { days.forEach { ColumnHeading(it, state, width) } }
            Row(Modifier.verticalScroll(rememberScrollState())) {
                days.forEach { day -> key(day) { DayColumn(day, state, width, on) } }
            }
        }
    }

@Composable
private fun ColumnHeading(day: LocalDate, state: CalendarState, width: Dp) {
    val isToday = day == state.today
    val words = dayInFull(day, isToday, state.on(day).size)
    Column(
        Modifier
            .width(width)
            .padding(AaruSpace.xsmall)
            .clearAndSetSemantics {
                contentDescription = words
                heading()
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            weekdayWords(day),
            color = if (isToday) AaruTheme.colors.accent else AaruTheme.colors.muted,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1
        )
        Text(
            shortDay(day),
            color = if (isToday) AaruTheme.colors.accent else AaruTheme.colors.ink,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun DayColumn(day: LocalDate, state: CalendarState, width: Dp, on: CalendarCallbacks) {
    val tint = if (day == state.today) AaruTheme.colors.accent.copy(alpha = AaruAlpha.tint) else AaruTheme.colors.paper
    Column(
        Modifier
            .width(width)
            .heightIn(min = 320.dp)
            .padding(horizontal = 2.dp)
            .background(tint, MaterialTheme.shapes.extraLarge)
            .padding(AaruSpace.xsmall)
            .padding(bottom = AaruSpace.section),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.small)
    ) {
        state.on(day).forEach { entry ->
            key(entry.key) { AiringCard(entry, state, on, Modifier.fillMaxWidth()) }
        }
    }
}
