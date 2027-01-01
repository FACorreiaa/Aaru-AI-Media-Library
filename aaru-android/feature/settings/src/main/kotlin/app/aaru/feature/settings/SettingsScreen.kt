package app.aaru.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.R as Design

/** What the account menu's Settings opens. It grows as its pages are built (AND-093). */
@Composable
public fun SettingsScreen(places: SettingsPlaces, modifier: Modifier = Modifier): Unit =
    SettingsPage(stringResource(Design.string.settings), places.onBack, modifier) {
        Destination(
            R.drawable.ic_imported,
            stringResource(R.string.settings_import),
            stringResource(R.string.settings_import_body),
            places.onImport
        )
        Destination(
            R.drawable.ic_export,
            stringResource(R.string.your_data),
            stringResource(R.string.settings_data_body),
            places.onData
        )
        Destination(
            Design.drawable.ic_account,
            stringResource(R.string.account),
            stringResource(R.string.settings_account_body),
            places.onAccount
        )
    }

@Composable
private fun Destination(icon: Int, name: String, body: String, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = 64.dp)
            .padding(horizontal = AaruSpace.large, vertical = AaruSpace.small),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.large),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = AaruTheme.colors.accent)
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Muted(body)
        }
        Icon(painterResource(Design.drawable.ic_next), contentDescription = null, tint = AaruTheme.colors.muted)
    }
}

/** A list's lines stay short enough to read on a wide window. */
internal val WIDEST = 720.dp
