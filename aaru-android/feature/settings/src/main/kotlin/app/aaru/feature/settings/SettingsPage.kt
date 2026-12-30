package app.aaru.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.R as Design

/** One page of settings: its name with the way back, and rows that scroll under it. */
@Composable
internal fun SettingsPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    rows: @Composable ColumnScope.() -> Unit
) {
    Scaffold(modifier, topBar = { PageBar(title, onBack) }, contentWindowInsets = WindowInsets()) { inside ->
        Box(
            Modifier
                .padding(inside)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                Modifier
                    .widthIn(max = WIDEST)
                    .padding(bottom = AaruSpace.xxlarge),
                content = rows
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PageBar(title: String, onBack: () -> Unit) {
    TopAppBar(
        title = { Text(title, Modifier.semantics { heading() }, fontWeight = FontWeight.SemiBold) },
        navigationIcon = {
            IconButton(onBack) { Icon(painterResource(Design.drawable.ic_back), stringResource(Design.string.back)) }
        },
        windowInsets = WindowInsets.statusBars,
        colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = AaruTheme.colors.paper)
    )
}

/** A row that does what it says. While [working] it turns, and takes no tap. */
@Composable
internal fun DoesRow(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = AaruTheme.colors.ink,
    enabled: Boolean = true,
    working: Boolean = false
) {
    val busy = stringResource(Design.string.working)
    Row(
        modifier
            .fillMaxWidth()
            .clickable(enabled = enabled && !working, role = Role.Button, onClick = onClick)
            .semantics { if (working) stateDescription = busy }
            .heightIn(min = 56.dp)
            .padding(horizontal = AaruSpace.large, vertical = AaruSpace.small),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.large),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            Modifier.weight(1f),
            color = if (enabled) color else AaruTheme.colors.muted,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium
        )
        if (working) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
    }
}

/** A row that opens a page, with what is set there. */
@Composable
internal fun OpensRow(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, value: String? = null) {
    Row(
        modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = AaruSpace.large, vertical = AaruSpace.small),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        value?.let { Text(it, color = AaruTheme.colors.muted, style = MaterialTheme.typography.bodyLarge) }
        Icon(painterResource(Design.drawable.ic_next), contentDescription = null, tint = AaruTheme.colors.muted)
    }
}

/** What a page explains, or what came of a row, which is read out when it appears. */
@Composable
internal fun PageNote(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = AaruTheme.colors.muted,
    isNews: Boolean = false
) {
    Text(
        text,
        modifier
            .padding(horizontal = AaruSpace.large, vertical = AaruSpace.small)
            .semantics { if (isNews) liveRegion = LiveRegionMode.Polite },
        color = color,
        style = MaterialTheme.typography.bodyMedium
    )
}

/** Asks before something that cannot be taken back. */
@Composable
internal fun AskDialog(title: String, body: String, yes: String, no: String, onYes: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onYes) { Text(yes, color = AaruTheme.colors.danger) } },
        dismissButton = { TextButton(onNo) { Text(no) } }
    )
}

/** Why something did not happen: the server's own words, or that it was not reached, after [what] did not. */
@Composable
internal fun whyNot(what: String, why: CallResult.Failure): String = when (why) {
    CallResult.Offline -> stringResource(R.string.not_reached, what)
    is CallResult.Refused -> why.message ?: what
}
