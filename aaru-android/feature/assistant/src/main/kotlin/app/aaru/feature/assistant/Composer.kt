package app.aaru.feature.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.R as Design

/** The card's foot, ready to type in. A question that is too long stays, so it can be cut down. */
@Composable
internal fun Composer(isAnswering: Boolean, onSend: (String) -> Boolean) {
    val words = rememberTextFieldState()
    val field = remember { FocusRequester() }
    val label = stringResource(Design.string.ask_aaru)
    val tooLong = isTooLong(words.text.toString())
    LaunchedEffect(field) { field.requestFocus() }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = AaruSpace.medium, end = AaruSpace.small)
            .padding(vertical = AaruSpace.small),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.small)
    ) {
        if (tooLong) {
            Text(
                stringResource(R.string.assistant_too_long),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = AaruTheme.colors.muted,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
            verticalAlignment = Alignment.Bottom
        ) {
            OutlinedTextField(
                words,
                Modifier
                    .weight(1f)
                    .focusRequester(field)
                    .semantics { contentDescription = label },
                placeholder = { Text(label) },
                lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
                shape = MaterialTheme.shapes.large
            )
            FilledIconButton(
                { if (onSend(words.text.toString())) words.clearText() },
                Modifier.padding(bottom = AaruSpace.xsmall),
                enabled = !isAnswering && !tooLong && words.text.isNotBlank()
            ) {
                Icon(painterResource(Design.drawable.ic_send), stringResource(R.string.assistant_send))
            }
        }
    }
}
