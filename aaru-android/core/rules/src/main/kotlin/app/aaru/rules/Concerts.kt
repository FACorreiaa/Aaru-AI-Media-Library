package app.aaru.rules

import app.aaru.api.generated.models.Concert
import app.aaru.api.generated.models.ConcertPlace
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime

/** How far around the centre to look. Kilometres in every country, as the server asks for them. */
public enum class ConcertRadius(public val km: Int) { Near(km = 25), Middle(km = 50), Far(km = 100) }

/**
 * A point to look around, only ever rounded to about a kilometre. "Use my location" keeps one in memory for
 * the visit: it is never saved, here or on the server.
 */
@ConsistentCopyVisibility
public data class ConcertPoint private constructor(val latitude: BigDecimal, val longitude: BigDecimal) {
    public companion object {
        public fun of(latitude: Double, longitude: Double): ConcertPoint =
            ConcertPoint(latitude.rounded(), longitude.rounded())

        private fun Double.rounded() = toBigDecimal().setScale(2, RoundingMode.HALF_UP)
    }
}

/** Whose concerts to list (MUS-010): one performer by the provider's [id], or every event with the [name] in it. */
public data class ConcertArtist(val name: String, val id: String? = null)

/**
 * What a list of concerts is asked for with.
 *
 * @property point the user's own place. Null looks around the saved city.
 * @property artist null lists everything around.
 * @property anywhere an [artist]'s concerts wherever they are.
 */
public data class ConcertSearch(
    val radius: ConcertRadius = ConcertRadius.Middle,
    val point: ConcertPoint? = null,
    val artist: ConcertArtist? = null,
    val anywhere: Boolean = false
) {
    /** An artist's concerts wherever they are need no centre. */
    val isAnywhere: Boolean get() = artist != null && anywhere
}

/** "Lisbon, Portugal": what tells two cities of one name apart. Null when there is nothing past the name. */
public val ConcertPlace.detail: String?
    get() = listOfNotNull(region, country)
        .filter { it.isNotBlank() && it != name }
        .joinToString()
        .ifEmpty { null }

/** The day at the venue. It is never moved to the user's time zone. */
public val Concert.day: LocalDate?
    get() = try {
        LocalDate.parse(localDate)
    } catch (_: DateTimeException) {
        null
    }

/** The time at the venue, when it is announced. */
public val Concert.time: LocalTime?
    get() = try {
        localTime?.let(LocalTime::parse)
    } catch (_: DateTimeException) {
        null
    }

/** The provider's page for tickets. Anything but a web page is not opened. */
public val Concert.tickets: String?
    get() = url.takeIf { it.startsWith("https://") || it.startsWith("http://") }

/** A name as it is searched for, or null when it is too short for the server. */
public fun searchable(typed: String): String? = typed.trim().take(MOST_LETTERS).takeIf { it.length >= FEWEST_LETTERS }

private const val FEWEST_LETTERS = 2
private const val MOST_LETTERS = 100
