package app.aaru.feature.sports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.R as Design
import app.aaru.design.dayWords
import app.aaru.design.numeral
import app.aaru.rules.DaySpan
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit

/** The chosen day, the way back to today, the calendar, and the days around it. */
@Composable
internal fun DayBar(state: SportsState, onDay: (LocalDate) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth().padding(start = AaruSpace.large, end = AaruSpace.xsmall),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                dayTitle(state.place.day, state.today),
                Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (state.place.day != state.today) {
                TextButton({ onDay(state.today) }) { Text(stringResource(R.string.sports_today)) }
            }
            IconButton({ choosing = true }) {
                Icon(painterResource(R.drawable.ic_day), stringResource(R.string.sports_choose_day))
            }
        }
        DayStrip(state, onDay)
    }
    if (choosing) {
        DayPicker(state.place.day, state.span, onClose = { choosing = false }) {
            choosing = false
            onDay(it)
        }
    }
}

/** A year either way, with the chosen day in the middle. */
@Composable
private fun DayStrip(state: SportsState, onDay: (LocalDate) -> Unit) {
    val span = state.span
    val days = remember(span) { span.days }
    val chosen = ChronoUnit.DAYS.between(span.first, state.place.day).toInt()
    val scroll = rememberLazyListState((chosen - BEFORE).coerceAtLeast(0))
    LaunchedEffect(scroll, chosen) { scroll.bringToMiddle(chosen) }
    LazyRow(
        Modifier.fillMaxWidth().padding(bottom = AaruSpace.small).selectableGroup(),
        scroll,
        PaddingValues(horizontal = AaruSpace.small)
    ) {
        items(days, key = { it.toEpochDay() }) { day ->
            StripDay(day, isChosen = day == state.place.day, isToday = day == state.today) { onDay(day) }
        }
    }
}

private suspend fun LazyListState.bringToMiddle(index: Int) {
    val width = layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: return
    val room = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
    animateScrollToItem(index, (width - room) / 2)
}

@Composable
private fun StripDay(day: LocalDate, isChosen: Boolean, isToday: Boolean, onClick: () -> Unit) {
    val colors = AaruTheme.colors
    val words = listOfNotNull(
        dayWords(day, "EEEEdMMMMyyyy"),
        if (isToday) stringResource(R.string.sports_today) else null
    ).joinToString()
    Column(
        Modifier
            .clip(MaterialTheme.shapes.medium)
            .background(if (isChosen) colors.ink else colors.paper)
            .selectable(isChosen, role = Role.Tab, onClick = onClick)
            .widthIn(min = 52.dp)
            .padding(horizontal = AaruSpace.small, vertical = AaruSpace.small)
            .clearAndSetSemantics {
                contentDescription = words
                selected = isChosen
                role = Role.Tab
                onClick {
                    onClick()
                    true
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            day.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, LocalLocale.current.platformLocale),
            color = if (isChosen) colors.paper else colors.muted,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            softWrap = false
        )
        Text(
            numeral(day.dayOfMonth),
            color = when {
                isChosen -> colors.paper
                isToday -> colors.accent
                else -> colors.ink
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPicker(day: LocalDate, span: DaySpan, onClose: () -> Unit, onChoose: (LocalDate) -> Unit) {
    val picked = rememberDatePickerState(
        initialSelectedDateMillis = day.pickerMillis,
        yearRange = span.first.year..span.last.year,
        selectableDates = remember(span) { Within(span) }
    )
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(
                { picked.selectedDateMillis?.let { onChoose(pickedDay(it)) } },
                enabled = picked.selectedDateMillis != null
            ) { Text(stringResource(R.string.sports_choose)) }
        },
        dismissButton = { TextButton(onClose) { Text(stringResource(Design.string.cancel)) } }
    ) { DatePicker(picked) }
}

@OptIn(ExperimentalMaterial3Api::class)
private class Within(private val span: DaySpan) : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long) = pickedDay(utcTimeMillis) in span

    override fun isSelectableYear(year: Int) = year in span.first.year..span.last.year
}

/** The picker has a day as its midnight in UTC, wherever the user is. */
internal val LocalDate.pickerMillis: Long get() = atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

internal fun pickedDay(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atOffset(ZoneOffset.UTC).toLocalDate()

/** How many days stand before the chosen one until the strip knows its width. */
private const val BEFORE = 3
