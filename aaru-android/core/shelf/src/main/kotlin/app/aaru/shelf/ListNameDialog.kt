package app.aaru.shelf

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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.R as Design

/** Names a new list, or with a [name] renames that one. */
@Composable
public fun ListNameDialog(state: NameSaving, onSave: (String) -> Unit, onCancel: () -> Unit, name: String? = null) {
    val text = rememberTextFieldState(name.orEmpty(), TextRange(0, name.orEmpty().length))
    val focus = remember { FocusRequester() }
    val typed = text.text.toString().trim()
    val ready = typed.isNotEmpty() && !state.saving
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(if (name == null) R.string.list_new else R.string.list_rename)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
                OutlinedTextField(
                    state = text,
                    modifier = Modifier.focusRequester(focus),
                    label = { Text(stringResource(R.string.list_name)) },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done
                    ),
                    onKeyboardAction = { if (ready) onSave(typed) }
                )
                state.problem?.let {
                    Text(
                        failureWords(it),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = AaruTheme.colors.danger
                    )
                }
            }
        },
        confirmButton = {
            TextButton({ onSave(typed) }, enabled = ready) { Text(stringResource(Design.string.save)) }
        },
        dismissButton = { TextButton(onCancel) { Text(stringResource(Design.string.cancel)) } }
    )
}
