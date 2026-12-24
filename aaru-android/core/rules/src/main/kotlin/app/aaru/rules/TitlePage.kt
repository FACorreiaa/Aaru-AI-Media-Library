package app.aaru.rules

import app.aaru.api.generated.models.AlbumTrack
import app.aaru.api.generated.models.Episode
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.Season
import app.aaru.api.generated.models.TitleDetail
import java.time.Instant
import kotlin.math.roundToInt

public val Episode.ref: EpisodeRef get() = EpisodeRef(season, number)

/** Extras, which no count and no "next" includes. */
public val Season.isSpecials: Boolean get() = number == 0

/** The seasons in the order they are watched, specials last. */
public val TitleDetail.orderedSeasons: List<Season>
    get() = seasons.orEmpty().sortedWith(compareBy({ it.isSpecials }, { it.number }))

/** The server's rule: a date gone by, or no date on a show that is over. */
public fun TitleDetail.hasAired(episode: Episode, now: Instant): Boolean =
    episode.airsAt?.let { !it.toInstant().isAfter(now) }
        ?: (status == TitleDetail.Status.ended || status == TitleDetail.Status.canceled)

public fun TitleDetail.aired(season: Season, now: Instant): Set<EpisodeRef> =
    season.episodes.filter { hasAired(it, now) }.mapTo(mutableSetOf()) { it.ref }

/** Every aired episode a show's progress counts. */
public fun TitleDetail.aired(now: Instant): Set<EpisodeRef> =
    orderedSeasons.filterNot { it.isSpecials }.flatMapTo(mutableSetOf()) { aired(it, now) }

public fun TitleDetail.episode(ref: EpisodeRef): Episode? =
    seasons?.find { it.number == ref.season }?.episodes?.find { it.number == ref.number }

/** The episode [steps] away in the seasons' order, or null past either end. */
public fun TitleDetail.neighbour(ref: EpisodeRef, steps: Int): EpisodeRef? {
    val all = orderedSeasons.flatMap { season -> season.episodes.map { it.ref } }
    val at = all.indexOf(ref)
    return if (at < 0) null else all.getOrNull(at + steps)
}

/** A running show with every aired episode watched. [next] is null when no date is known. */
public data class CaughtUp(val next: Episode?)

/** Null for anything else, a show that is over included. */
public fun caughtUp(entry: LibraryEntry, title: TitleDetail?, now: Instant): CaughtUp? {
    val level = entry.progress?.let { it.airedCount > 0 && it.watchedCount >= it.airedCount } == true
    val over = title?.status == TitleDetail.Status.ended || title?.status == TitleDetail.Status.canceled
    if (!level || over || entry.status == LibraryStatus.finished) return null
    val next = title?.orderedSeasons.orEmpty()
        .filterNot { it.isSpecials }
        .flatMap { it.episodes }
        .filter { it.airsAt?.toInstant()?.isAfter(now) == true }
        .minByOrNull { checkNotNull(it.airsAt).toInstant() }
    return CaughtUp(next)
}

/** Whether a rewatch or reread can start (LIB-008). An answer without the server's flag goes by the status. */
public val LibraryEntry.mayRevisit: Boolean
    get() = canRevisit ?: (status == LibraryStatus.finished && title.type != MediaType.album)

/** One disc of an album, its tracks in order. */
public data class Disc(val number: Int, val tracks: List<AlbumTrack>)

public fun discs(tracks: List<AlbumTrack>): List<Disc> = tracks
    .groupBy { it.disc }
    .toSortedMap()
    .map { (number, onIt) -> Disc(number, onIt.sortedBy { it.position }) }

/** How long the album is, or null while the length of a track is not known. */
public fun albumMinutes(tracks: List<AlbumTrack>): Int? {
    val lengths = tracks.map { it.lengthMs ?: return null }
    return (lengths.sumOf { it.toLong() } / MILLIS_A_MINUTE).roundToInt()
}

private const val MILLIS_A_MINUTE = 60_000.0

/** A country as `/v1/titles/{id}/watch` takes it: exactly two letters, so "419" (Latin America) is none. */
public fun watchRegion(country: String?): String? = country?.uppercase()?.takeIf { it.matches(Regex("[A-Z]{2}")) }
