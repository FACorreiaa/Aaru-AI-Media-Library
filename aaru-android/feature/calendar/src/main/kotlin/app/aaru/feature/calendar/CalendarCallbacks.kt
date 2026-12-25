package app.aaru.feature.calendar

import app.aaru.api.generated.models.CalendarEntry
import app.aaru.rules.CalendarFilter
import app.aaru.rules.CalendarLook
import java.util.UUID

/** Where the calendar leads. */
public class CalendarPlaces(public val onOpen: (UUID) -> Unit = {}, public val onSearch: () -> Unit = {})

/** What the calendar's parts ask for. [onAiring] shows an airing up close, or with null closes it. */
internal class CalendarCallbacks(
    val to: CalendarPlaces = CalendarPlaces(),
    val onRefresh: () -> Unit = {},
    val onMove: (Move) -> Unit = {},
    val onLook: ((CalendarLook) -> CalendarLook) -> Unit = {},
    val onAiring: (CalendarEntry?) -> Unit = {},
    val onMark: (CalendarEntry, Boolean) -> Unit = { _, _ -> }
) {
    val onClearFilters: () -> Unit = { onLook { it.copy(filter = CalendarFilter()) } }
}
