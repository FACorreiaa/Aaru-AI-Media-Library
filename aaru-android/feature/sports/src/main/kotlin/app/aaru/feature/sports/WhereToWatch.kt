package app.aaru.feature.sports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.SportBroadcast
import app.aaru.api.generated.models.SportEventDetail
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.SectionTitle
import app.aaru.rules.WatchCountry
import app.aaru.rules.channelsByCountry

/** The channels of the user's own country first, and every other country's folded. Aaru plays nothing itself. */
@Composable
internal fun WhereToWatch(detail: SportEventDetail, onCountry: () -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
        SectionTitle(stringResource(R.string.sports_watch))
        val locale = LocalLocale.current.platformLocale
        val country = detail.watchCountryCode?.let { WatchCountry.of(it, locale).name }
        if (country == null) {
            Muted(stringResource(R.string.sports_country_first), lines = Int.MAX_VALUE)
            TextButton(onCountry) { Text(stringResource(R.string.sports_choose_country)) }
        } else {
            val none = detail.inYourCountry.isEmpty()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Muted(
                    stringResource(if (none) R.string.sports_no_channel_in else R.string.sports_watch_in, country),
                    Modifier.weight(1f),
                    lines = Int.MAX_VALUE
                )
                val says = stringResource(R.string.sports_change_country)
                TextButton(onCountry, Modifier.semantics { contentDescription = says }) {
                    Text(stringResource(R.string.sports_change))
                }
            }
            detail.inYourCountry.forEach { Channel(it) }
        }
        if (detail.elsewhere.isNotEmpty()) {
            Elsewhere(detail.elsewhere)
        } else if (detail.inYourCountry.isEmpty()) {
            Muted(stringResource(R.string.sports_no_channels), lines = Int.MAX_VALUE)
        }
    }

@Composable
private fun Elsewhere(channels: List<SportBroadcast>) {
    var open by rememberSaveable { mutableStateOf(false) }
    Fold(stringResource(R.string.sports_other_countries), open, { open = !open }) {
        channelsByCountry(channels, LocalLocale.current.platformLocale).forEach { (country, shown) ->
            Text(
                country ?: stringResource(R.string.sports_elsewhere),
                Modifier.padding(top = AaruSpace.medium).semantics { heading() },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            shown.forEach { Channel(it) }
        }
    }
}

@Composable
private fun Channel(channel: SportBroadcast) = Row(
    Modifier.fillMaxWidth().padding(vertical = AaruSpace.xsmall),
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    Icon(
        painterResource(R.drawable.ic_channel),
        contentDescription = null,
        Modifier.size(20.dp),
        tint = AaruTheme.colors.muted
    )
    Text(channel.channel, Modifier.weight(1f))
}
