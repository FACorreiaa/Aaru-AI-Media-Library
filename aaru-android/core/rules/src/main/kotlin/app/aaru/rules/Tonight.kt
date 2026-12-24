package app.aaru.rules

import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.ContinueEntry
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.TitleSummary
import app.aaru.api.generated.models.Tonight
import app.aaru.api.generated.models.TonightPick
import java.time.LocalDate
import java.util.UUID

/** One thing to watch or read tonight (AG-005), and where it came from. */
public sealed interface Pick {
    public val item: UUID
    public val title: TitleSummary

    /** The card its tick is for, when there is an aired episode to mark. */
    public val next: ContinueEntry?

    /** Null for a book or a film. */
    public val episode: EpisodeRef?
    public val episodeName: String?

    public data class Continuing(override val next: ContinueEntry) : Pick {
        override val item: UUID get() = next.libraryItemId
        override val title: TitleSummary get() = next.title
        override val episode: EpisodeRef get() = next.next
        override val episodeName: String? get() = next.nextName
    }

    /** It airs today, so nothing says yet that it can be marked. */
    public data class Airing(val entry: CalendarEntry) : Pick {
        override val item: UUID get() = entry.libraryItemId
        override val title: TitleSummary get() = entry.title
        override val next: ContinueEntry? get() = null
        override val episode: EpisodeRef get() = EpisodeRef(entry.season, entry.number)
        override val episodeName: String? get() = entry.episodeName
    }

    /** The server's. Its card says which episode is next: it moves on with a tick, and the pick does not. */
    public data class Ranked(val pick: TonightPick, override val next: ContinueEntry?) : Pick {
        override val item: UUID get() = pick.libraryItemId
        override val title: TitleSummary get() = pick.title
        override val episode: EpisodeRef? get() = if (next == null) pick.episode else next.next
        override val episodeName: String? get() = if (next == null) pick.episodeName else next.nextName
    }
}

/**
 * The card whose season can be marked in one tap: only while aired episodes after the next one remain in
 * it. With one left it is the episode's own tick.
 */
public val Pick.season: ContinueEntry? get() = next?.takeIf { !it.isFinale && it.remainingCount > 1 }

/** What Home leads with, and at most one more. */
public data class TonightPicks(val first: Pick, val also: Pick?) {
    public companion object {
        /** The server's picks in its order, less what is [hidden]. Null when none is left. */
        public fun ranked(
            picks: List<TonightPick>,
            continuing: List<ContinueEntry>,
            hidden: Set<UUID> = emptySet()
        ): TonightPicks? = picks
            .filter { it.libraryItemId !in hidden }
            .map { pick ->
                val card = continuing.find { it.libraryItemId == pick.libraryItemId }
                Pick.Ranked(pick, card.takeIf { pick.kind == TonightPick.Kind.`continue` })
            }.firstTwo()

        /**
         * Made on the device: the show at the top of Continue watching, then the first of what airs [today],
         * then the rest of Continue watching. Never one show twice.
         */
        public fun composed(
            continuing: List<ContinueEntry>,
            today: List<CalendarEntry>,
            hidden: Set<UUID> = emptySet()
        ): TonightPicks? {
            val cards = continuing.map(Pick::Continuing)
            return (cards.take(1) + today.map(Pick::Airing) + cards.drop(1)).filter { it.item !in hidden }.firstTwo()
        }

        private fun List<Pick>.firstTwo(): TonightPicks? =
            firstOrNull()?.let { first -> TonightPicks(first, find { it.item != first.item }) }
    }
}

/** Whether the server's answer is for the day the user is in. An older one is made again on the device. */
public fun Tonight.isFor(day: LocalDate): Boolean = this.day == day
