package app.aaru.design

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/** Asks before a title leaves the library with everything the user put on it. */
@Composable
public fun RemoveDialog(title: String, onRemove: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.remove_title, title)) },
        text = { Text(stringResource(R.string.remove_body)) },
        confirmButton = {
            TextButton(onRemove) { Text(stringResource(R.string.remove_confirm), color = AaruTheme.colors.danger) }
        },
        dismissButton = { TextButton(onCancel) { Text(stringResource(R.string.cancel)) } }
    )
}
