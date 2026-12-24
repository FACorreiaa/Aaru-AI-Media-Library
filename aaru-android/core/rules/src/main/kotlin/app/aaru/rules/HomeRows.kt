package app.aaru.rules

import app.aaru.api.generated.models.ContinueEntry
import app.aaru.api.generated.models.DiscoverRow
import app.aaru.api.generated.models.DiscoverRowKind
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryCounts
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.StatsTotals
import app.aaru.api.generated.models.UnfinishedEntry
import java.time.DateTimeException
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit

/**
 * The card once its episode is marked, before the server says what is next: the one after it in the
 * season, and one fewer left. Null when that was the last one aired.
 */
public fun ContinueEntry.ticked(): ContinueEntry? = if (remainingCount <= 1) {
    null
} else {
    copy(
        next = EpisodeRef(next.season, next.number + 1),
        nextName = null,
        isFinale = false,
        remainingCount = remainingCount - 1,
        remainingMinutes = (remainingMinutes - (nextRuntimeMinutes ?: 0)).coerceAtLeast(0)
    )
}

/** How many weeks it has been left alone, one at least. */
public fun UnfinishedEntry.weeks(now: OffsetDateTime): Int =
    (ChronoUnit.DAYS.between(since, now) / DAYS_IN_WEEK).coerceAtLeast(1).toInt()

private const val DAYS_IN_WEEK = 7

public operator fun LibraryCounts.get(status: LibraryStatus): Int = when (status) {
    LibraryStatus.wishlist -> wishlist
    LibraryStatus.inProgress -> inProgress
    LibraryStatus.onHold -> onHold
    LibraryStatus.finished -> finished
    LibraryStatus.dropped -> dropped
}

public val LibraryCounts.total: Int get() = wishlist + inProgress + onHold + finished + dropped

/** Everything finished, of any kind. */
public val StatsTotals.finished: Int
    get() = moviesFinished + showsFinished + animeFinished + booksFinished + albumsFinished + (mangaFinished ?: 0)

/** Null for a row of a kind added after this app was built. */
public val DiscoverRow.shelfKind: MediaKind?
    get() = when (kind) {
        DiscoverRowKind.film -> MediaKind.Film
        DiscoverRowKind.show -> MediaKind.Show
        DiscoverRowKind.anime -> MediaKind.Anime
        DiscoverRowKind.manga -> MediaKind.Manga
        DiscoverRowKind.book -> MediaKind.Book
        DiscoverRowKind.album -> MediaKind.Music
        DiscoverRowKind.unknown -> null
    }

/**
 * Discover's rows for Home (DISC-001): the first row of each kind the user keeps, the one kept most
 * leading, then more of those kinds, then any. [kept] is the kind of every title in the library; kinds
 * kept as often go in the order they first come in it. A row for its kind's own page is never here.
 */
public fun discoverForHome(rows: List<DiscoverRow>, kept: List<MediaKind>): List<DiscoverRow> {
    val shown = rows.filter { it.items.isNotEmpty() && it.kindPageOnly != true && it.shelfKind != null }
    val byCount = kept.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    val firsts = byCount.mapNotNull { kind -> shown.find { it.shelfKind == kind } }
    val more = shown.filter { it.shelfKind in byCount }
    return (firsts + more + shown).distinctBy { it.id }.take(MOST_ROWS)
}

private const val MOST_ROWS = 3

/** When something in Discover is out, for its badge. */
public sealed interface Release {
    public data object Out : Release

    public data object Today : Release

    public data object Tomorrow : Release

    public data class InDays(val count: Int) : Release

    /** A week off or more. [thisYear] says whether the year has to be named. */
    public data class On(val date: LocalDate, val thisYear: Boolean) : Release

    public companion object {
        private const val WEEK = 7
        private const val IN_THEATERS = "movies_in_theaters"

        /** Null with no date, one that cannot be read, or a past one, which only the row in theaters says. */
        public fun of(releaseDate: String?, row: String, today: LocalDate): Release? {
            val date = try {
                LocalDate.parse(releaseDate.orEmpty())
            } catch (_: DateTimeException) {
                return null
            }
            val days = ChronoUnit.DAYS.between(today, date).toInt()
            return when {
                days < 0 -> Out.takeIf { row == IN_THEATERS }
                days == 0 -> Today
                days == 1 -> Tomorrow
                days < WEEK -> InDays(days)
                else -> On(date, date.year == today.year)
            }
        }
    }
}

/** Which part of the day it is, for the line Home opens with. */
public enum class Daypart {
    Morning,
    Day,
    Evening,
    Night;

    public companion object {
        private val morning = 5..7
        private val day = 8..16
        private val evening = 17..20

        public fun of(hour: Int): Daypart = when (hour) {
            in morning -> Morning
            in day -> Day
            in evening -> Evening
            else -> Night
        }
    }
}
