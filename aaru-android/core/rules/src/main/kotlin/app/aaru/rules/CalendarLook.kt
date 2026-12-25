package app.aaru.rules

import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.TitleSummary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

public enum class CalendarView { Week, Month, Missed }

/** What the calendar shows (CAL-003), of what is loaded already: changing it never waits for the network. */
public data class CalendarFilter(
    val hidesWatched: Boolean = false,
    val episodes: Episodes = Episodes.All,
    val kind: Kind = Kind.All
) {
    public enum class Episodes { All, Premieres, Finales }

    public enum class Kind { All, Shows, Anime }

    /** It may hide something. */
    public val isActive: Boolean get() = this != CalendarFilter()

    public fun matches(entry: CalendarEntry): Boolean = !(hidesWatched && entry.watched) &&
        when (episodes) {
            Episodes.All -> true
            Episodes.Premieres -> entry.kind == CalendarEntry.Kind.premiere
            Episodes.Finales -> entry.kind == CalendarEntry.Kind.finale
        } &&
        when (kind) {
            Kind.All -> true
            Kind.Shows -> !entry.title.isAnime
            Kind.Anime -> entry.title.isAnime
        }
}

/** How the user left the calendar. [byChannel] (CAL-005) is a layout and hides nothing, so it is no filter. */
public data class CalendarLook(
    val view: CalendarView = CalendarView.Week,
    val filter: CalendarFilter = CalendarFilter(),
    val byChannel: Boolean = false
)

/** One episode of one library item, whatever else changes about it. */
public data class AiringKey(val item: UUID, val episode: EpisodeRef)

public val CalendarEntry.episode: EpisodeRef get() = EpisodeRef(season, number)

public val CalendarEntry.key: AiringKey get() = AiringKey(libraryItemId, episode)

/** What makes an episode stand out. */
public enum class AiringBadge { Premiere, NewSeason, Finale }

public val CalendarEntry.badge: AiringBadge?
    get() = when (kind) {
        CalendarEntry.Kind.premiere -> if (season <= 1) AiringBadge.Premiere else AiringBadge.NewSeason
        CalendarEntry.Kind.finale -> AiringBadge.Finale
        CalendarEntry.Kind.regular, CalendarEntry.Kind.unknown -> null
    }

/** The rule of every client and the server: a date alone counts from midnight UTC. */
public fun CalendarEntry.hasAired(now: Instant): Boolean = !airsAt.toInstant().isAfter(now)

/** What has not aired cannot be marked, but a mark already there can be taken off. */
public fun CalendarEntry.canMark(now: Instant): Boolean = watched || hasAired(now)

private val inAirOrder = compareBy<CalendarEntry>({ it.airsAt.toInstant() }, { it.season }, { it.number })

/** What airs each day where the user is. In a day, what has no known time comes first. */
public fun List<CalendarEntry>.byDay(zone: ZoneId): Map<LocalDate, List<CalendarEntry>> = sortedWith(
    compareBy({ it.airTimeKnown }, { it.airsAt.toInstant() }, { it.title.title }, { it.season }, { it.number })
).groupBy { it.day(zone) }

/** What airs on one channel or streamer. A null [name] is every title that names none. */
public data class AiringChannel(val name: String?, val entries: List<CalendarEntry>)

/** The busiest first, then by name, and what names no channel last. */
public fun List<CalendarEntry>.byChannel(): List<AiringChannel> = groupBy { it.title.network?.trim()?.ifEmpty { null } }
    .map { (name, entries) -> AiringChannel(name, entries.sortedWith(inAirOrder)) }
    .sortedWith(
        compareBy<AiringChannel> { it.name == null }
            .thenByDescending { it.entries.size }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name.orEmpty() }
    )

/** One show's aired episodes without a tick, oldest first: the order to catch up in. */
public data class MissedShow(val item: UUID, val title: TitleSummary, val episodes: List<CalendarEntry>) {
    /** Null while the length of any of them is not known. */
    public val minutes: Int? get() = episodes.sumOf { it.runtimeMinutes ?: return null }
}

/** The show with the oldest miss first. */
public fun List<CalendarEntry>.missed(now: Instant): List<MissedShow> = filter { !it.watched && it.hasAired(now) }
    .sortedWith(inAirOrder)
    .groupBy { it.libraryItemId }
    .map { (item, episodes) -> MissedShow(item, episodes.first().title, episodes) }
