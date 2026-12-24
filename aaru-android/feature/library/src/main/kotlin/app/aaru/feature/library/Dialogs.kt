package app.aaru.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.then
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme

@Composable
internal fun PageDialog(title: String, page: Int?, onSave: (Int) -> Unit, onCancel: () -> Unit) {
    val text = rememberTextFieldState(page?.toString().orEmpty())
    val focus = remember { FocusRequester() }
    val typed = text.text.toString().toIntOrNull()
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.now_page)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
                Text(stringResource(R.string.now_page_question, title))
                OutlinedTextField(
                    state = text,
                    modifier = Modifier.focusRequester(focus),
                    label = { Text(stringResource(R.string.now_page)) },
                    inputTransformation = InputTransformation.maxLengthReject(LONGEST_PAGE).then {
                        if (!asCharSequence().all(Char::isDigit)) revertAllChanges()
                    },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    onKeyboardAction = { typed?.let(onSave) }
                )
            }
        },
        confirmButton = {
            TextButton({ typed?.let(onSave) }, enabled = typed != null) { Text(stringResource(R.string.now_save)) }
        },
        dismissButton = { TextButton(onCancel) { Text(stringResource(R.string.now_cancel)) } }
    )
}

private const val LONGEST_PAGE = 5

@Composable
internal fun RemoveDialog(title: String, onRemove: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.remove_title, title)) },
        text = { Text(stringResource(R.string.remove_body)) },
        confirmButton = {
            TextButton(onRemove) { Text(stringResource(R.string.remove_confirm), color = AaruTheme.colors.danger) }
        },
        dismissButton = { TextButton(onCancel) { Text(stringResource(R.string.now_cancel)) } }
    )
}
