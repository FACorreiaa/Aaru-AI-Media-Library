package app.aaru.rules

import app.aaru.api.generated.models.SportEntityPage
import app.aaru.api.generated.models.SportFavorites
import app.aaru.api.generated.models.SportSchedule
import app.aaru.api.generated.models.SportStandings
import app.aaru.api.generated.models.SportStandingsList
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * What an answer about sports says of when to ask again.
 *
 * @property pending the server is still fetching a part of it.
 * @property live something in it is being played.
 */
public data class SportsSeen(val pending: Boolean, val live: Boolean) {
    /** Two answers on one screen. */
    public operator fun plus(other: SportsSeen): SportsSeen = SportsSeen(pending || other.pending, live || other.live)
}

public fun SportFavorites.seen(now: Instant): SportsSeen = SportsSeen(
    pending = items.any { it.pending },
    live = items.any { it.live.isNotEmpty() || it.next?.isLiveOrDue(now) == true }
)

public fun SportSchedule.seen(now: Instant): SportsSeen =
    SportsSeen(pending, live = groups.any { group -> group.events.any { it.isLiveOrDue(now) } })

public fun SportEntityPage.seen(now: Instant): SportsSeen =
    SportsSeen(pending, live = live.isNotEmpty() || next.any { it.isLiveOrDue(now) })

/** A table does not move while a match is on. */
public fun SportStandingsList.seen(): SportsSeen = SportsSeen(pending || items.any { it.pending }, live = false)

public fun SportStandings.seen(): SportsSeen = SportsSeen(pending, live = false)

/** When what is on screen is asked for again. One for each look at a screen. */
public class SportsPace {
    private var quick = 0
    private var last = SportsSeen(pending = false, live = false)

    /**
     * The wait before the next time: seconds while the server is still fetching, a minute and a half while
     * something is live or the server takes long. Null when nothing will change. An answer that did not come
     * is null [seen] and changes nothing, so a match is still followed after a moment without a connection.
     */
    public fun next(seen: SportsSeen?): Duration? {
        val now = seen ?: last
        last = now
        if (!now.pending) quick = 0
        return when {
            seen?.pending == true && quick < QUICK_TRIES -> QUICK.also { quick++ }
            now.pending || now.live -> SLOW
            else -> null
        }
    }

    public companion object {
        public val QUICK: Duration = 4.seconds
        public val SLOW: Duration = 90.seconds
        public const val QUICK_TRIES: Int = 4
    }
}
