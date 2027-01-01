package app.aaru.feature.sports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.FilterField
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.SectionTitle
import app.aaru.rules.WatchCountry
import app.aaru.rules.WordFilter

/** Picks the country to watch in, and removes it. */
@Composable
internal fun CountryPicker(state: CountryState, onChoose: (String?) -> Unit) {
    val words = rememberTextFieldState()
    val locale = LocalLocale.current.platformLocale
    val all = remember(locale) { WatchCountry.all(locale) }
    val filter = WordFilter(words.text.toString())
    val shown = all.filter { filter.matches(it.name) }
    val row = @Composable { country: WatchCountry ->
        CountryRow(country, state, enabled = state.saving == null) { onChoose(country.code) }
    }
    Column(Modifier.imePadding().padding(horizontal = AaruSpace.large)) {
        SectionTitle(stringResource(R.string.sports_watch))
        FilterField(
            words,
            stringResource(R.string.sports_country),
            Modifier.padding(vertical = AaruSpace.medium),
            clear = stringResource(R.string.sports_country_clear)
        )
        state.problem?.let {
            val says = (it as? CallResult.Refused)?.message
                ?: stringResource(
                    if (it ==
                        CallResult.Offline
                    ) {
                        Design.string.offline
                    } else {
                        R.string.sports_country_not_saved
                    }
                )
            Text(says, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = AaruTheme.colors.danger)
        }
        LazyColumn {
            if (words.text.isBlank()) {
                all.find { it.code == state.saved }?.let { saved ->
                    item("saved") { Saved(saved, state.saving == null) { onChoose(null) } }
                }
                WatchCountry.suggested(locale)?.takeIf { it.code != state.saved }?.let { suggested ->
                    item("suggested-name") { Muted(stringResource(R.string.sports_suggested), small = true) }
                    item("suggested") { row(suggested) }
                }
                item("all") { Muted(stringResource(R.string.sports_all_countries), small = true) }
            }
            if (shown.isEmpty()) item("none") { QuietLine(stringResource(R.string.sports_no_country)) }
            items(shown, key = { it.code }) { row(it) }
        }
    }
}

@Composable
private fun Saved(country: WatchCountry, enabled: Boolean, onRemove: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp),
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    Text(country.name, Modifier.weight(1f))
    val says = stringResource(R.string.sports_remove_this, country.name)
    TextButton(onRemove, Modifier.semantics { contentDescription = says }, enabled = enabled) {
        Text(
            stringResource(R.string.sports_remove),
            color = if (enabled) AaruTheme.colors.danger else AaruTheme.colors.muted
        )
    }
}

@Composable
private fun CountryRow(country: WatchCountry, state: CountryState, enabled: Boolean, onClick: () -> Unit) {
    val busy = stringResource(Design.string.working)
    val isSaving = state.saving == country.code
    val isSaved = state.saved == country.code
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled, role = Role.Button, onClick = onClick)
            .semantics {
                selected = isSaved
                if (isSaving) stateDescription = busy
            }
            .heightIn(min = 48.dp)
            .padding(vertical = AaruSpace.small),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(country.name, Modifier.weight(1f))
        when {
            isSaving -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)

            isSaved -> Icon(
                painterResource(Design.drawable.ic_check),
                contentDescription = null,
                tint = AaruTheme.colors.accent
            )
        }
    }
}
