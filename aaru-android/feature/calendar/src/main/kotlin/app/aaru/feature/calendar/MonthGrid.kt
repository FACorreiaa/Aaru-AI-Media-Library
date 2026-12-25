package app.aaru.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.CalendarEntry
import app.aaru.design.AaruAlpha
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Poster
import app.aaru.design.dayWords
import app.aaru.rules.CalendarView
import app.aaru.rules.MediaKind
import app.aaru.rules.kind
import app.aaru.rules.monthGrid
import java.time.LocalDate
import java.time.YearMonth

private const val WEEK = 7

/** The month, with the ones next to it as buttons. */
@Composable
internal fun MonthSwitcher(month: YearMonth, onMove: (Move) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        MonthButton(month.minusMonths(1), Modifier.weight(1f)) { onMove(Move.Step(CalendarView.Month, -1)) }
        Text(
            dayWords(month.atDay(1), "MMMMyyyy"),
            Modifier
                .weight(2f)
                .semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        MonthButton(month.plusMonths(1), Modifier.weight(1f)) { onMove(Move.Step(CalendarView.Month, 1)) }
    }
}

@Composable
private fun MonthButton(month: YearMonth, modifier: Modifier, onClick: () -> Unit) {
    TextButton(onClick, modifier) { Text(dayWords(month.atDay(1), "MMM"), maxLines = 1) }
}

/** Whole weeks from a Monday, so the days of the months around it show too. */
@Composable
internal fun MonthDays(state: CalendarState, size: DaySize, onDay: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    val weeks = monthGrid(state.place.month).days.chunked(WEEK)
    Column(modifier.padding(horizontal = AaruSpace.small)) {
        Row {
            weeks.first().forEach { day ->
                Text(
                    weekdayWords(day),
                    // The days say it in full.
                    Modifier
                        .weight(1f)
                        .clearAndSetSemantics { },
                    color = AaruTheme.colors.muted,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        weeks.forEach { week ->
            Row { week.forEach { day -> GridDay(day, state, size, Modifier.weight(1f)) { onDay(day) } } }
        }
    }
}

@Composable
private fun GridDay(day: LocalDate, state: CalendarState, size: DaySize, modifier: Modifier, onClick: () -> Unit) {
    val colors = AaruTheme.colors
    val entries = state.on(day)
    val isToday = day == state.today
    val isSelected = day == state.place.day
    val inMonth = YearMonth.from(day) == state.place.month
    val words = dayInFull(day, isToday, entries.size)
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier
            .heightIn(min = size.height * LocalDensity.current.fontScale.coerceAtLeast(1f))
            .padding(1.dp)
            .clip(shape)
            .background(if (isToday) colors.accent.copy(alpha = AaruAlpha.tint) else colors.paper)
            .border(if (isSelected) 2.dp else 1.dp, if (isSelected) colors.ink else colors.line, shape)
            .selectable(isSelected, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = AaruSpace.xsmall)
            .clearAndSetSemantics {
                contentDescription = words
                selected = isSelected
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            day.dayOfMonth.toString(),
            color = when {
                isToday -> colors.accent
                inMonth -> colors.ink
                else -> colors.muted
            },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (inMonth) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
        SmallPosters(entries, size)
    }
}

/** All of them when they fit, or all but the last place, which counts the rest. */
@Composable
private fun SmallPosters(entries: List<CalendarEntry>, size: DaySize) {
    val fit = if (entries.size <= size.posters) entries.size else size.posters - 1
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        entries.take(fit).forEach {
            Poster(
                it.title.posterUrl,
                it.title.kind ?: MediaKind.Show,
                Modifier.width(size.poster),
                MaterialTheme.shapes.extraSmall
            )
        }
        if (entries.size > fit) {
            Text(
                stringResource(R.string.calendar_more, entries.size - fit),
                color = AaruTheme.colors.muted,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
