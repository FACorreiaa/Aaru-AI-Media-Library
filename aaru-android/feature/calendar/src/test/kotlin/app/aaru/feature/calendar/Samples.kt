package app.aaru.feature.calendar

import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.CalendarEntry.Kind
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.TitleSummary
import app.aaru.data.CallResult
import app.aaru.data.calendar.Airings
import app.aaru.rules.CalendarFilter
import app.aaru.rules.CalendarLook
import app.aaru.rules.CalendarView
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.util.UUID

/** A Thursday evening, where it is tomorrow in UTC already. */
internal val now: ZonedDateTime = ZonedDateTime.parse("2026-12-24T19:30:00-05:00[America/New_York]")
internal val today: LocalDate = now.toLocalDate()

internal fun id(name: String): UUID = UUID.nameUUIDFromBytes(name.toByteArray())

private fun title(name: String, network: String?) =
    TitleSummary(id("title $name"), MediaType.show, name, false, ExternalIds(tmdb = name), network = network)

/** [at] with a time, or a date alone. */
private fun airing(
    show: String,
    season: Int,
    number: Int,
    at: String,
    name: String? = null,
    network: String? = null,
    kind: Kind = Kind.regular
): CalendarEntry {
    val known = 'T' in at
    return CalendarEntry(
        libraryItemId = id(show),
        title = title(show, network),
        season = season,
        number = number,
        airsAt = OffsetDateTime.parse(if (known) at else "${at}T00:00:00Z"),
        airTimeKnown = known,
        watched = false,
        kind = kind,
        episodeName = name,
        runtimeMinutes = 50
    )
}

internal val severance = airing(
    "Severance",
    2,
    5,
    "2026-12-22T21:00:00-05:00",
    "Trojan's Horse",
    "Apple TV+"
).copy(watched = true)
internal val pluribus = airing("Pluribus", 1, 8, "2026-12-23T21:00:00-05:00", "Charm Offensive", "Apple TV+")
internal val slowHorses =
    airing("Slow Horses", 5, 1, "2026-12-24T18:00:00-05:00", "Bad Dates", "Apple TV+", Kind.premiere)
internal val frieren = airing("Frieren: Beyond Journey's End", 1, 28, "2026-12-24", network = "Crunchyroll")
    .run { copy(title = title.copy(isAnime = true)) }
internal val pitt = airing("The Pitt", 2, 15, "2026-12-24T21:00:00-05:00", "9:00 P.M.", "HBO Max", Kind.finale)
internal val andor = airing("Andor", 1, 1, "2026-12-26", "Kassa", kind = Kind.premiere)

internal val entries = listOf(
    airing("Pluribus", 1, 6, "2026-12-09T21:00:00-05:00", "HDP", "Apple TV+"),
    airing("Pluribus", 1, 7, "2026-12-16T21:00:00-05:00", "The Gap", "Apple TV+"),
    severance,
    pluribus,
    slowHorses,
    frieren,
    pitt,
    andor,
    airing("Severance", 2, 6, "2026-12-29T21:00:00-05:00", "Attila", "Apple TV+"),
    airing("The Bear", 5, 1, "2026-12-29", "Next", "FX", Kind.premiere)
)

/** Everything a view can ask for is there. */
internal fun loaded(entries: List<CalendarEntry> = app.aaru.feature.calendar.entries) =
    Airings(entries, app.aaru.rules.DaySpan(today.minusMonths(3), today.plusMonths(3)))

internal val offline = Airings(problem = CallResult.Offline)

internal fun state(
    view: CalendarView = CalendarView.Week,
    airings: Airings = loaded(),
    filter: CalendarFilter = CalendarFilter(),
    byChannel: Boolean = false,
    place: Place = Place(today),
    pending: Set<UUID> = emptySet(),
    opened: CalendarEntry? = null
) = calendarState(airings, CalendarLook(view, filter, byChannel), place, now, pending, opened)

internal fun entryOf(airing: CalendarEntry) = LibraryEntry(
    airing.libraryItemId,
    airing.title,
    LibraryStatus.inProgress,
    false,
    now.toOffsetDateTime(),
    now.toOffsetDateTime(),
    false
)
