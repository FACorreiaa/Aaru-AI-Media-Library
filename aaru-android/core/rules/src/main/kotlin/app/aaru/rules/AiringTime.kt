package app.aaru.rules

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** How far off an airing is, as the user would say it. Minutes and hours only for an exact air time. */
public sealed interface AiringTime {
    public data class Minutes(val count: Int) : AiringTime

    public data class Hours(val count: Int) : AiringTime

    public data object Today : AiringTime

    public data object Tomorrow : AiringTime

    public data class Days(val count: Int) : AiringTime

    public companion object {
        private const val HOUR = 60L
        private const val SOON = 12 * HOUR

        public fun of(airsAt: OffsetDateTime, airTimeKnown: Boolean, now: ZonedDateTime): AiringTime {
            val minutes = Duration.between(now, airsAt).toMinutes()
            val days = ChronoUnit.DAYS.between(now.toLocalDate(), airsAt.airDate(airTimeKnown, now.zone))
            return when {
                airTimeKnown && airsAt.isAfter(now.toOffsetDateTime()) && minutes < HOUR ->
                    Minutes(minutes.coerceAtLeast(1).toInt())

                airTimeKnown && airsAt.isAfter(
                    now.toOffsetDateTime()
                ) && minutes < SOON -> Hours((minutes / HOUR).toInt())

                days < 1 -> Today

                days == 1L -> Tomorrow

                else -> Days(days.toInt())
            }
        }
    }
}

/** The day it airs where the user is. A date alone is midnight UTC of that date, so it is read in UTC. */
private fun OffsetDateTime.airDate(airTimeKnown: Boolean, here: ZoneId): LocalDate =
    atZoneSameInstant(if (airTimeKnown) here else ZoneOffset.UTC).toLocalDate()

/** The day an episode airs, as one says it in a sentence: "airs Tuesday", "airs Jan 9". */
public sealed interface AirDay {
    public data object Today : AirDay

    public data object Tomorrow : AirDay

    /** Within the week. */
    public data class Weekday(val day: DayOfWeek) : AirDay

    /** [near] enough that the year need not be said. */
    public data class On(val date: LocalDate, val near: Boolean) : AirDay

    public companion object {
        private const val WEEK = 7
        private const val MOST_OF_A_YEAR = 300

        public fun of(airsAt: OffsetDateTime, airTimeKnown: Boolean, now: ZonedDateTime): AirDay {
            val date = airsAt.airDate(airTimeKnown, now.zone)
            val days = ChronoUnit.DAYS.between(now.toLocalDate(), date).toInt()
            return when {
                days < 1 -> Today
                days == 1 -> Tomorrow
                days < WEEK -> Weekday(date.dayOfWeek)
                else -> On(date, near = days < MOST_OF_A_YEAR)
            }
        }
    }
}
