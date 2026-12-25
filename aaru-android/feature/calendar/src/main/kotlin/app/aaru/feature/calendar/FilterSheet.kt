package app.aaru.feature.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Choice
import app.aaru.design.ChoiceStrip
import app.aaru.design.Muted
import app.aaru.design.SectionTitle
import app.aaru.design.SwitchRow
import app.aaru.rules.CalendarFilter
import app.aaru.rules.CalendarFilter.Episodes
import app.aaru.rules.CalendarFilter.Kind
import app.aaru.rules.CalendarLook
import app.aaru.rules.CalendarView

/** What the calendar shows (CAL-003), and by day or by channel (CAL-005). Each change shows at once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FilterSheet(look: CalendarLook, on: CalendarCallbacks, onClose: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = AaruTheme.colors.paper
    ) { Filters(look, on) }
}

@Composable
internal fun Filters(look: CalendarLook, on: CalendarCallbacks, modifier: Modifier = Modifier) {
    fun filter(change: (CalendarFilter) -> CalendarFilter) = on.onLook { it.copy(filter = change(it.filter)) }
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = AaruSpace.xlarge),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)
    ) {
        SectionTitle(stringResource(R.string.calendar_filters), Modifier.padding(horizontal = AaruSpace.large))
        if (look.view != CalendarView.Missed) {
            Pick(
                stringResource(R.string.calendar_group_by),
                listOf(
                    Choice(false, stringResource(R.string.calendar_by_day)),
                    Choice(true, stringResource(R.string.calendar_by_channel))
                ),
                look.byChannel
            ) { byChannel -> on.onLook { it.copy(byChannel = byChannel) } }
        }
        Pick(
            stringResource(R.string.calendar_episodes),
            listOf(
                Choice(Episodes.All, stringResource(R.string.calendar_all_episodes)),
                Choice(Episodes.Premieres, stringResource(R.string.calendar_premieres)),
                Choice(Episodes.Finales, stringResource(R.string.calendar_finales))
            ),
            look.filter.episodes
        ) { episodes -> filter { it.copy(episodes = episodes) } }
        Pick(
            stringResource(R.string.calendar_kind),
            listOf(
                Choice(Kind.All, stringResource(R.string.calendar_all_kinds)),
                Choice(Kind.Shows, stringResource(R.string.calendar_shows)),
                Choice(Kind.Anime, stringResource(R.string.calendar_anime))
            ),
            look.filter.kind
        ) { kind -> filter { it.copy(kind = kind) } }
        // What was missed has no tick to hide.
        if (look.view != CalendarView.Missed) {
            SwitchRow(
                stringResource(R.string.calendar_hide_watched),
                look.filter.hidesWatched,
                Modifier.padding(horizontal = AaruSpace.large)
            ) { hides -> filter { it.copy(hidesWatched = hides) } }
        }
        TextButton(
            on.onClearFilters,
            Modifier.padding(horizontal = AaruSpace.small),
            enabled = look.filter.isActive
        ) { Text(stringResource(R.string.calendar_clear)) }
    }
}

@Composable
private fun <T> Pick(label: String, choices: List<Choice<T>>, selected: T, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)) {
        Muted(label, Modifier.padding(horizontal = AaruSpace.large))
        ChoiceStrip(choices, selected, onSelect, label)
    }
}
