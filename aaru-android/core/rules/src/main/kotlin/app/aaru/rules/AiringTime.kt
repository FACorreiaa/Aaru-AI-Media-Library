package app.aaru.rules

import java.time.Duration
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
            // A date alone is midnight UTC of that date, so it is read in UTC.
            val zone: ZoneId = if (airTimeKnown) now.zone else ZoneOffset.UTC
            val days = ChronoUnit.DAYS.between(now.toLocalDate(), airsAt.atZoneSameInstant(zone).toLocalDate())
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
