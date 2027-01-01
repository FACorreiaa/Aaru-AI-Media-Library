package app.aaru.design

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction

/**
 * Narrows what is already on the screen to the words typed (LIB-005). [hint] says what of. With [onSearch] the
 * words are looked for only once they are submitted.
 */
@Composable
public fun FilterField(
    words: TextFieldState,
    hint: String,
    modifier: Modifier = Modifier,
    clear: String = stringResource(R.string.filter_clear),
    onSearch: (() -> Unit)? = null
) {
    OutlinedTextField(
        state = words,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(hint) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
        trailingIcon = if (words.text.isEmpty()) {
            null
        } else {
            {
                IconButton({ words.clearText() }) {
                    Icon(painterResource(R.drawable.ic_close), clear)
                }
            }
        },
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
        onKeyboardAction = onSearch?.let { search -> KeyboardActionHandler { search() } },
        shape = MaterialTheme.shapes.medium
    )
}
