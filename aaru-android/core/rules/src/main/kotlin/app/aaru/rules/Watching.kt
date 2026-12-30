package app.aaru.rules

import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.WatchingItem
import java.time.Duration
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.util.UUID

/**
 * What a phone's Home opens on (HOME-001): the titles being watched, TV and anime apart, as short lists.
 * The section watched last comes first, and one with nothing in it is left out.
 *
 * @property backlog how many imports were never touched in Aaru (APP-019).
 */
public data class WatchingList(val sections: List<WatchingSection> = emptyList(), val backlog: Int = 0) {
    public val isEmpty: Boolean get() = sections.isEmpty() && backlog == 0

    public companion object {
        /**
         * [watching] says what is in progress and how far, so a tick shows at once. [facts], by library item
         * id, add what is left and what airs next.
         */
        public fun of(watching: NowTitles?, facts: Map<UUID, WatchingItem>, now: ZonedDateTime): WatchingList {
            if (watching == null) return WatchingList()
            val (anime, shows) = watching.active.partition { it.kind == MediaKind.Anime }
            val sections = listOf(shows, anime)
                .filter { it.isNotEmpty() }
                .sortedByDescending { items -> items.maxOf { it.entry.recentAt.toInstant() } }
                .map { items ->
                    WatchingSection(items.map { WatchingRow.of(it, facts[it.entry.id], now) }.sortedWith(rowsInOrder))
                }
            return WatchingList(sections, watching.backlog.size)
        }

        /** Rows come by what was watched last, which stays the order of those that are otherwise equal. */
        private val rowsInOrder = compareBy<WatchingRow>(
            { !it.isPlayable },
            { it.isPlayable && !it.isNew },
            { if (it.isPlayable) OffsetDateTime.MIN else it.airsAt ?: OffsetDateTime.MAX }
        )
    }
}

/** Everything in one section, in order: never empty, and all of it anime or none. */
public data class WatchingSection(val rows: List<WatchingRow>) {
    public val isAnime: Boolean get() = rows.first().item.kind == MediaKind.Anime

    /** A film in progress sits with TV. */
    public val hasFilms: Boolean get() = rows.any { it.item.kind == MediaKind.Film }

    /** The few Home shows. */
    public val first: List<WatchingRow> get() = rows.take(MOST_SHOWN)

    public val hasMore: Boolean get() = rows.size > MOST_SHOWN

    /** What the Watching page is narrowed to for the rest: one kind, or with films all of them. */
    public val kind: MediaKind?
        get() = when {
            isAnime -> MediaKind.Anime
            hasFilms -> null
            else -> MediaKind.Show
        }

    private companion object {
        const val MOST_SHOWN = 4
    }
}

/**
 * @property isPlayable there is something to watch now: an aired episode, a film, or a rewatch.
 * @property isNew the newest episode left to watch aired in the last week.
 * @property left how many aired episodes are left, when that is worth saying.
 */
public data class WatchingRow(
    val item: NowItem,
    val isPlayable: Boolean,
    val isNew: Boolean,
    val line: WatchingLine,
    val left: Int?,
    internal val airsAt: OffsetDateTime?
) {
    internal companion object {
        private val NEW_FOR = Duration.ofDays(7)

        fun of(item: NowItem, facts: WatchingItem?, now: ZonedDateTime): WatchingRow {
            val rewatching = item.run != null
            val next = item.next.takeIf { !rewatching }
            val playable = item.next != null || item.kind == MediaKind.Film || rewatching
            val airing = facts?.nextAiring?.takeIf { !playable }
            val aired = item.entry.progress?.airedCount ?: 0
            // The facts were read before a tick made since then, and are about the episode before it.
            val current = facts?.takeIf { it.entry.progress?.nextEpisode == next }
            val remaining = current?.remainingCount ?: (aired - (item.entry.progress?.watchedCount ?: 0))
            return WatchingRow(
                item = item,
                isPlayable = playable,
                isNew = next != null && facts?.latestAiredAt?.isNew(now) == true,
                line = when {
                    next != null -> WatchingLine.Next(next, current?.nextName)

                    airing != null -> WatchingLine.Airs(
                        EpisodeRef(airing.season, airing.number),
                        AirDay.of(airing.airsAt, airing.airTimeKnown, now)
                    )

                    !playable && aired > 0 -> WatchingLine.CaughtUp

                    else -> WatchingLine.Progress
                },
                left = remaining.takeIf { next != null && it > 0 },
                airsAt = airing?.airsAt
            )
        }

        private fun OffsetDateTime.isNew(now: ZonedDateTime): Boolean {
            val since = Duration.between(this, now)
            return !since.isNegative && since < NEW_FOR
        }
    }
}

/** What a row says under its title. */
public sealed interface WatchingLine {
    /** [name] is not known until the server has said it for this episode. */
    public data class Next(val episode: EpisodeRef, val name: String?) : WatchingLine

    /** Up to date, and this airs next. */
    public data class Airs(val episode: EpisodeRef, val day: AirDay) : WatchingLine

    public data object CaughtUp : WatchingLine

    /** How far along it is: a film, a rewatch, or a show with nothing aired. */
    public data object Progress : WatchingLine
}
