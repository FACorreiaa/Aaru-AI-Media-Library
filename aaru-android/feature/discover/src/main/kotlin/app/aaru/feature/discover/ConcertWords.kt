package app.aaru.feature.discover

import android.icu.text.MeasureFormat
import android.icu.text.NumberFormat
import android.icu.util.LocaleData
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.icu.util.ULocale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import app.aaru.api.generated.models.Concert
import app.aaru.design.clockWords
import app.aaru.design.dayWords
import app.aaru.rules.ConcertRadius
import app.aaru.rules.day
import app.aaru.rules.time
import java.math.BigDecimal
import java.time.LocalDate

/** "50 km", the same in every country: the server asks in kilometres. */
@Composable
@ReadOnlyComposable
internal fun radiusWords(radius: ConcertRadius): String = stringResource(R.string.concerts_radius, radius.km)

/** "3.4 km", or "2.1 mi" where roads are measured in miles. [spoken] writes the unit out. */
@Composable
@ReadOnlyComposable
internal fun distanceWords(km: BigDecimal, spoken: Boolean = false): String {
    val locale = ULocale.forLocale(LocalLocale.current.platformLocale)
    val miles = LocaleData.getMeasurementSystem(locale) != LocaleData.MeasurementSystem.SI
    val number = NumberFormat.getInstance(locale).apply { maximumFractionDigits = 1 }
    val width = if (spoken) MeasureFormat.FormatWidth.WIDE else MeasureFormat.FormatWidth.SHORT
    val distance = if (miles) {
        Measure(km.toDouble() / KM_IN_A_MILE, MeasureUnit.MILE)
    } else {
        Measure(km, MeasureUnit.KILOMETER)
    }
    return MeasureFormat.getInstance(locale, width, number).format(distance)
}

/** "Radiohead, Monday, November 2, MEO Arena, Lisboa, 3.4 kilometers, 9:00 PM", for who listens to the row. */
@Composable
@ReadOnlyComposable
internal fun spokenWords(concert: Concert, today: LocalDate): String = listOfNotNull(
    concert.name,
    concert.day?.let { dayWords(it, if (it.year == today.year) "EEEEdMMMM" else "EEEEdMMMMy") },
    concert.venue,
    concert.city,
    concert.distanceKm?.let { distanceWords(it, spoken = true) },
    concert.time?.let { clockWords(it) }
).filter { it.isNotBlank() }.joinToString()

private const val KM_IN_A_MILE = 1.609344
