package app.aaru.rules

import app.aaru.api.generated.models.Listen
import app.aaru.api.generated.models.ListenTopItemsInner
import java.time.LocalDate
import java.time.ZoneId

/** What a top list ranks. */
public enum class ListenRank { Artists, Tracks, Albums }

/** Over which time: the last 7 or 30 days, this calendar year, or all of it. */
public enum class ListenSpan { Week, Month, Year, All }

/** One day where the user is, and what was played on it. */
public data class ListenDay(val day: LocalDate, val listens: List<Listen>)

/** [listens] under their days, both in the order they came: the newest first. */
public fun listenDays(listens: List<Listen>, zone: ZoneId): List<ListenDay> = listens
    .groupBy { it.listenedAt.atZoneSameInstant(zone).toLocalDate() }
    .map { (day, played) -> ListenDay(day, played) }

/** The album, or where it played while the album is not known. */
public val Listen.source: String? get() = (album ?: musicService)?.ifBlank { null }

/** What a row of a [rank]ed list is called. */
public fun ListenTopItemsInner.name(rank: ListenRank): String = when (rank) {
    ListenRank.Artists -> artist
    ListenRank.Tracks -> track ?: artist
    ListenRank.Albums -> album ?: artist
}

/** Whose it is. Null for an artist, who is the row's name. */
public fun ListenTopItemsInner.by(rank: ListenRank): String? = artist.takeIf { rank != ListenRank.Artists }
