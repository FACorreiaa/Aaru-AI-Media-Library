package app.aaru.shelf

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.MainButton
import app.aaru.design.OutlineButton
import app.aaru.design.SectionTitle

/** The question with everything it is about, for a page or a sheet that has no heading of its own. */
@Composable
public fun AiSharingDisclosure(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
        SectionTitle(stringResource(R.string.sharing_title))
        Text(stringResource(R.string.sharing_lead), color = AaruTheme.colors.muted)
        AiSharingDetails()
    }
}

/** What Aaru says before anything goes to its AI provider (PRV-002), under the question. The same on every client. */
@Composable
public fun AiSharingDetails(modifier: Modifier = Modifier) {
    Column(modifier.widthIn(max = 640.dp), verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
        listOf(R.string.sharing_asked, R.string.sharing_capture, R.string.sharing_account, R.string.sharing_groups)
            .forEach { Sent(stringResource(it)) }
        Text(
            stringResource(R.string.sharing_note),
            color = AaruTheme.colors.muted,
            style = MaterialTheme.typography.bodyMedium
        )
        val browser = LocalUriHandler.current
        // A phone without a browser stays here.
        TextButton({ runCatching { browser.openUri("https://aaruapp.com/privacy") } }) {
            Text(stringResource(R.string.sharing_privacy))
        }
    }
}

@Composable
private fun Sent(what: String) = Row(horizontalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
    Text("•", Modifier.clearAndSetSemantics { }, color = AaruTheme.colors.muted)
    Text(what)
}

/** The question where a feature first needs the answer. Closing the sheet is "Not now", which is no answer. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun AiSharingSheet(ask: SharingAsk, onAllow: () -> Unit, onNotNow: () -> Unit) {
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(onNotNow, sheetState = sheet, containerColor = AaruTheme.colors.paper) {
        AiSharingAsk(ask, onAllow, onNotNow)
    }
}

/** Both answers are the same size: neither is the quiet one. */
@Composable
public fun AiSharingAsk(ask: SharingAsk, onAllow: () -> Unit, onNotNow: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AaruSpace.xxlarge)
            .padding(bottom = AaruSpace.xxlarge),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)
    ) {
        AiSharingDisclosure()
        ask.problem?.let {
            Text(
                failureWords(it),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = AaruTheme.colors.danger
            )
        }
        OutlineButton(stringResource(R.string.sharing_not_now), onNotNow, enabled = !ask.answering)
        MainButton(stringResource(R.string.sharing_allow), onAllow, working = ask.answering)
    }
}
