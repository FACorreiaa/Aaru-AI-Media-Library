package app.aaru.rules

import app.aaru.api.generated.models.SportBroadcast
import java.text.Collator
import java.util.Locale

/** What shows an event in one country. [country] is null where the provider does not say. */
public data class CountryChannels(val country: String?, val channels: List<SportBroadcast>)

/** By country, in the reader's order. Those without one come last. */
public fun channelsByCountry(channels: List<SportBroadcast>, locale: Locale): List<CountryChannels> = channels
    .groupBy { it.country?.ifBlank { null } }
    .map { (country, shown) -> CountryChannels(country, shown) }
    .sortedWith(
        compareBy<CountryChannels> { it.country == null }
            .thenBy(Collator.getInstance(locale)) { it.country.orEmpty() }
    )

/** A country a match can be watched in. [code] is its ISO 3166-1 alpha-2 one. */
public data class WatchCountry(val code: String, val name: String) {
    public companion object {
        /** Called as [locale]'s reader calls it. */
        public fun of(code: String, locale: Locale): WatchCountry =
            WatchCountry(code, Locale.Builder().setRegion(code).build().getDisplayCountry(locale).ifEmpty { code })

        /** Every country, by name. */
        public fun all(locale: Locale): List<WatchCountry> = Locale.getISOCountries().map {
            of(it, locale)
        }.sortedWith(compareBy(Collator.getInstance(locale)) { it.name })

        /** The one the device is set to, offered first. It is not kept until it is picked. */
        public fun suggested(locale: Locale): WatchCountry? =
            locale.country.takeIf { it in Locale.getISOCountries() }?.let { of(it, locale) }
    }
}
