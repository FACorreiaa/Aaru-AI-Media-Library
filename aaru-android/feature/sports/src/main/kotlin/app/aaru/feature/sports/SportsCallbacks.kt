package app.aaru.feature.sports

import app.aaru.api.generated.models.SportEntityKind
import app.aaru.data.sports.MarksMade
import java.time.LocalDate

/** What a tap in Sports does. The empty defaults are for previews and pictures. */
internal class SportsCallbacks(
    val to: SportsPlaces = SportsPlaces(),
    val taps: SportTaps = SportTaps(),
    val onView: (SportsView) -> Unit = {},
    val onDay: (LocalDate) -> Unit = {},
    val onSwiped: (LocalDate) -> Unit = {},
    val onRefresh: () -> Unit = {}
)

/** What a tap on an event's page does. The empty defaults are for previews and pictures. */
internal class EventCallbacks(
    val to: SportsPlaces = SportsPlaces(),
    val taps: SportTaps = SportTaps(),
    val onRefresh: () -> Unit = {},
    val onTable: () -> Unit = {},
    val onCountry: () -> Unit = {}
)

/** What a tap on a league's, team's or player's page does. The empty defaults are for previews and pictures. */
internal class EntityCallbacks(
    val to: SportsPlaces = SportsPlaces(),
    val taps: SportTaps = SportTaps(),
    val onRefresh: () -> Unit = {}
)

/** What a tap while finding does. The empty defaults are for previews and pictures. */
internal class FindCallbacks(
    val to: SportsPlaces = SportsPlaces(),
    val taps: SportTaps = SportTaps(),
    val onKind: (SportEntityKind?) -> Unit = {},
    val onAgain: () -> Unit = {}
)

/** What the rows of leagues, teams and players need to show and do. */
internal class EntityTaps(val marks: MarksMade, val to: SportsPlaces, val taps: SportTaps)
