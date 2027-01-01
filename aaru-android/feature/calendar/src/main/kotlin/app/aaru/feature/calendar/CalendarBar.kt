package app.aaru.feature.calendar

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import app.aaru.design.AaruTheme
import app.aaru.design.AskAaruButton
import app.aaru.design.R as Design
import app.aaru.rules.CalendarView

/** The name, the way through time, and the filters. A wide week also moves by a day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarBar(state: CalendarState, isWide: Boolean, onMove: (Move) -> Unit, onFilters: () -> Unit) {
    TopAppBar(
        title = {
            Text(
                stringResource(R.string.calendar_title),
                Modifier.semantics { heading() },
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        actions = {
            AskAaruButton("calendar")
            val look = state.look ?: return@TopAppBar
            when (look.view) {
                CalendarView.Week -> WeekSteps(state, isWide, onMove)
                CalendarView.Month -> MonthSteps(state, onMove)
                CalendarView.Missed -> Unit
            }
            FiltersButton(look.filter.isActive, onFilters)
        },
        windowInsets = WindowInsets.statusBars,
        colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = AaruTheme.colors.paper)
    )
}

@Composable
private fun WeekSteps(state: CalendarState, isWide: Boolean, onMove: (Move) -> Unit) {
    val back = if (isWide) R.drawable.ic_previous_week else Design.drawable.ic_previous
    val on = if (isWide) R.drawable.ic_next_week else Design.drawable.ic_next
    Act(back, stringResource(R.string.calendar_previous_week)) { onMove(Move.Step(CalendarView.Week, -1)) }
    if (isWide) {
        Act(Design.drawable.ic_previous, stringResource(R.string.calendar_previous_day)) { onMove(Move.Days(-1)) }
    }
    TodayButton(state, CalendarView.Week, onMove)
    if (isWide) {
        Act(Design.drawable.ic_next, stringResource(R.string.calendar_next_day)) { onMove(Move.Days(1)) }
    }
    Act(on, stringResource(R.string.calendar_next_week)) { onMove(Move.Step(CalendarView.Week, 1)) }
}

@Composable
private fun MonthSteps(state: CalendarState, onMove: (Move) -> Unit) {
    Act(Design.drawable.ic_previous, stringResource(R.string.calendar_previous_month)) {
        onMove(Move.Step(CalendarView.Month, -1))
    }
    TodayButton(state, CalendarView.Month, onMove)
    Act(Design.drawable.ic_next, stringResource(R.string.calendar_next_month)) {
        onMove(Move.Step(CalendarView.Month, 1))
    }
}

@Composable
private fun TodayButton(state: CalendarState, view: CalendarView, onMove: (Move) -> Unit) =
    Act(R.drawable.ic_today, stringResource(R.string.calendar_today), enabled = !state.place.isAt(state.today, view)) {
        onMove(Move.Today)
    }

@Composable
private fun FiltersButton(active: Boolean, onClick: () -> Unit) {
    val on = stringResource(R.string.calendar_filters_on)
    IconButton(onClick, Modifier.semantics { if (active) stateDescription = on }) {
        BadgedBox({ if (active) Badge(containerColor = AaruTheme.colors.accent) }) {
            Icon(painterResource(R.drawable.ic_filter), stringResource(R.string.calendar_filters))
        }
    }
}

@Composable
private fun Act(@DrawableRes icon: Int, name: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick, enabled = enabled) { Icon(painterResource(icon), name) }
}
