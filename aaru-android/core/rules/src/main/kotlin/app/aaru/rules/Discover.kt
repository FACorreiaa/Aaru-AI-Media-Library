package app.aaru.rules

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.DiscoverRow
import java.time.LocalDate
import java.time.Month
import java.util.Locale

private val today = setOf(MediaKind.Film, MediaKind.Show, MediaKind.Anime)

/** Discover's own rows, in the server's order: books, manga and albums are on their own pages (DISC-004). */
public fun discoverToday(rows: List<DiscoverRow>): List<DiscoverRow> =
    rows.filter { it.shelfKind in today && it.items.isNotEmpty() }

/** A title the filter over Discover found. [row] is the first one that has it, which its badge goes by. */
public data class DiscoverMatch(val row: String, val hit: CatalogHit)

/** Every title of [rows] with these words in its name or byline, each once (LIB-005). */
public fun discoverMatches(rows: List<DiscoverRow>, words: String): List<DiscoverMatch> {
    val filter = WordFilter(words)
    return rows.flatMap { row -> row.items.map { DiscoverMatch(row.id, it) } }
        .distinctBy { it.hit.key }
        .filter { filter.matches(it.hit.title, it.hit.byline) }
}

/** Where [rows] came from, to be credited. */
public fun discoverProviders(rows: List<DiscoverRow>): List<String> =
    rows.flatMap { it.items }.mapNotNull { it.kind }.map { it.provider }.distinct().sortedBy(providers::indexOf)

private val providers = listOf("TMDB", "AniList", "Open Library", "ListenBrainz")

private val MediaKind.provider: String
    get() = when (this) {
        MediaKind.Film, MediaKind.Show -> "TMDB"
        MediaKind.Anime, MediaKind.Manga -> "AniList"
        MediaKind.Book -> "Open Library"
        MediaKind.Music -> "ListenBrainz"
    }

/** The country as the server takes it, or null for a region that is none, such as "419" for Latin America. */
public fun regionOf(locale: Locale): String? =
    locale.country.uppercase(Locale.ROOT).takeIf { it.length == 2 && it.all { letter -> letter in 'A'..'Z' } }

/** A quarter of the year, as anime is counted. */
public enum class Season {
    Winter,
    Spring,
    Summer,
    Fall;

    public val first: Month get() = Month.of(ordinal * MONTHS + 1)
    public val last: Month get() = first + (MONTHS - 1L)

    internal companion object {
        const val MONTHS = 3
    }
}

/** One season of one year (DISC-002). */
public data class SeasonOfYear(val season: Season, val year: Int) {
    /** [by] seasons later, or earlier. */
    public fun shifted(by: Int): SeasonOfYear {
        val all = year * Season.entries.size + season.ordinal + by
        return SeasonOfYear(Season.entries[all.mod(Season.entries.size)], all.floorDiv(Season.entries.size))
    }

    /** The server lists 1970 to the year after this one. */
    public fun isListed(today: LocalDate): Boolean = year in FIRST_YEAR..today.year + 1

    public companion object {
        private const val FIRST_YEAR = 1970

        public fun of(date: LocalDate): SeasonOfYear =
            SeasonOfYear(Season.entries[(date.monthValue - 1) / Season.MONTHS], date.year)
    }
}

/** What a season lists. */
public enum class SeasonKind(public val provider: String) {
    Anime("AniList"),
    NewShows("TMDB"),
    Returning("TMDB"),
    Films("TMDB")
}
