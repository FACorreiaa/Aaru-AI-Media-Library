package app.aaru.rules

import app.aaru.api.generated.models.SportEntity
import app.aaru.api.generated.models.SportEntityKind
import app.aaru.api.generated.models.SportEvent
import app.aaru.api.generated.models.SportEventStatus
import app.aaru.api.generated.models.SportSide
import java.time.DateTimeException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A league, team or player by the provider's id, which is unique within its kind. */
public data class SportRef(val kind: SportEntityKind, val id: String)

public val SportEntity.ref: SportRef get() = SportRef(kind, id)

/** The sports Aaru has a symbol for. The server sends no crest, badge or photo (SPT-016). */
public enum class Sport {
    Soccer,
    Basketball,
    Football,
    Baseball,
    Hockey,
    Fighting,
    Wrestling,
    Tennis,
    Motorsport,
    Other;

    public companion object {
        /** By the provider's own name for it. */
        public fun of(name: String?): Sport = when (name?.trim()?.lowercase()) {
            "soccer" -> Soccer
            "basketball" -> Basketball
            "american football" -> Football
            "baseball" -> Baseball
            "ice hockey" -> Hockey
            "fighting" -> Fighting
            "wrestling" -> Wrestling
            "tennis" -> Tennis
            "motorsport" -> Motorsport
            else -> Other
        }
    }
}

/** A UFC or WWE card: a name, and no home and away. */
public val SportEvent.isCard: Boolean get() = home == null && away == null

/** Whether the sides' scores say anything yet. */
public val SportEvent.hasScore: Boolean
    get() = status == SportEventStatus.live || status == SportEventStatus.finished

/** The side that won. Null until it is over, on a draw, and for a card. */
public val SportEvent.winner: SportSide?
    get() {
        val ahead = (home?.score ?: return null).compareTo(away?.score ?: return null)
        return when {
            status != SportEventStatus.finished || ahead == 0 -> null
            ahead > 0 -> home
            else -> away
        }
    }

/** "67′" and "45+2′" for a minute, "HT" or "Q3" as it is given. Null when the provider sends none. */
public val SportEvent.clock: String?
    get() = progress?.trim()?.ifEmpty { null }?.let { if (it.matches(MINUTE)) "$it′" else it }

private val MINUTE = Regex("""\d[\d+]*""")

/** The day it is on where the user is. One whose time is not known yet is on the day it is announced for. */
public fun SportEvent.dayIn(zone: ZoneId): LocalDate? = startsAt?.atZoneSameInstant(zone)?.toLocalDate()
    ?: try {
        LocalDate.parse(day)
    } catch (_: DateTimeException) {
        null
    }

/** Live, or begun within three hours without having been marked live: reading it again should bring its score. */
public fun SportEvent.isLiveOrDue(now: Instant): Boolean {
    val start = startsAt?.toInstant()
    return when {
        status == SportEventStatus.live -> true
        status != SportEventStatus.scheduled || start == null -> false
        else -> start <= now && Duration.between(start, now) < DUE
    }
}

private val DUE = Duration.ofHours(3)

/** The days Sports can show: a year either way from [today] (SPT-010). */
public fun sportDays(today: LocalDate): DaySpan = DaySpan(today.minusDays(FURTHEST), today.plusDays(FURTHEST))

private const val FURTHEST = 366L
