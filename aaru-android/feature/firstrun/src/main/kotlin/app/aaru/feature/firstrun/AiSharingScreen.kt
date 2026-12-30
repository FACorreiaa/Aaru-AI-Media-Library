package app.aaru.feature.firstrun

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.MainButton
import app.aaru.design.OutlineButton
import app.aaru.design.whole

/**
 * "Let Aaru use AI with your data?" (PRV-002), before anything goes to the AI provider. The words are
 * `docs/privacy.md`'s, the same on every client. Both answers are the same size: neither is the quiet one.
 */
@Composable
internal fun AiSharingScreen(state: FirstRunState, on: FirstRunCallbacks, modifier: Modifier = Modifier) = FirstRunPage(
    head = PageHead(stringResource(R.string.sharing_title), stringResource(R.string.sharing_lead)),
    ways = state.ways(on),
    tall = true,
    modifier = modifier,
    foot = {
        ProblemLine(state.problem)
        OutlineButton(
            stringResource(R.string.sharing_decline),
            { on.onAnswer(false) },
            enabled = !state.busy,
            working = state.answering == false
        )
        MainButton(
            stringResource(R.string.sharing_allow),
            { on.onAnswer(true) },
            enabled = !state.busy,
            working = state.answering == true
        )
    }
) {
    whole("details") {
        Column(Modifier.widthIn(max = 640.dp), verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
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
}

@Composable
private fun Sent(what: String) = Row(horizontalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
    Text("•", Modifier.clearAndSetSemantics { }, color = AaruTheme.colors.muted)
    Text(what)
}
