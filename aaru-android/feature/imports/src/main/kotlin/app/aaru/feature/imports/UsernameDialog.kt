package app.aaru.feature.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.R as Design
import app.aaru.shelf.failureWords

/** Asks for the username of a public account. It stays open, with why, until the import is under way. */
@Composable
internal fun UsernameDialog(asking: Asking, onStart: (String) -> Unit, onCancel: () -> Unit) {
    val text = rememberTextFieldState()
    val focus = remember { FocusRequester() }
    val typed = text.text.toString().trim()
    val ready = typed.isNotEmpty() && !asking.saving.saving
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.import_username_title, stringResource(asking.source.title))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
                Note(stringResource(asking.source.usernameNote))
                OutlinedTextField(
                    state = text,
                    modifier = Modifier.focusRequester(focus),
                    label = { Text(stringResource(R.string.import_username)) },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Go
                    ),
                    onKeyboardAction = { if (ready) onStart(typed) }
                )
                asking.saving.problem?.let {
                    Text(
                        failureWords(it),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = AaruTheme.colors.danger
                    )
                }
            }
        },
        confirmButton = {
            TextButton({ onStart(typed) }, enabled = ready) { Text(stringResource(R.string.import_username_start)) }
        },
        dismissButton = { TextButton(onCancel) { Text(stringResource(Design.string.cancel)) } }
    )
}
