package app.aaru.feature.title

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.input.then
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.aaru.design.Muted
import app.aaru.design.R as Design

/**
 * What is typed in place of [saved]. A field still showing what was saved before takes the new value;
 * one the user has changed keeps their words, so saving never puts old text over a newer change.
 */
@Composable
private fun rememberDraft(saved: String): TextFieldState {
    val field = rememberTextFieldState(saved)
    var before by rememberSaveable { mutableStateOf(saved) }
    LaunchedEffect(saved) {
        if (field.text.toString() == before) field.setTextAndPlaceCursorAtEnd(saved)
        before = saved
    }
    return field
}

/** One number the user keeps: a page, a percent, a chapter. Save shows once it is another. */
@Composable
internal fun NumberField(
    label: String,
    saved: Int?,
    onSave: (Int) -> Unit,
    modifier: Modifier = Modifier,
    outOf: Int? = null,
    most: Int = Int.MAX_VALUE
) {
    val field = rememberDraft(saved?.toString().orEmpty())
    val typed = field.text.toString().toIntOrNull()?.takeIf { it <= most }
    val changed = typed != null && typed != saved
    val focus = LocalFocusManager.current
    val save = { if (typed != null && changed) onSave(typed) }
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(label)
            outOf?.let { Muted(stringResource(R.string.number_of, it)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (changed) {
                val name = stringResource(R.string.number_save, label)
                val saveAndClose = {
                    save()
                    focus.clearFocus()
                }
                TextButton(saveAndClose, Modifier.semantics { contentDescription = name }) {
                    Text(stringResource(Design.string.save))
                }
            }
            OutlinedTextField(
                state = field,
                modifier = Modifier
                    .width(NUMBER_WIDTH * LocalDensity.current.fontScale)
                    .semantics { contentDescription = label },
                inputTransformation = InputTransformation.maxLengthReject(LONGEST_NUMBER).then {
                    if (!asCharSequence().all(Char::isDigit)) revertAllChanges()
                },
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                onKeyboardAction = { done ->
                    save()
                    done()
                }
            )
        }
    }
}

/** Its Save stands by the heading, which the keyboard leaves in view. */
@Composable
internal fun NotesField(saved: String, onSave: (String) -> Unit, modifier: Modifier = Modifier) {
    val field = rememberDraft(saved)
    val focus = LocalFocusManager.current
    val name = stringResource(R.string.notes)
    Column(modifier) {
        FlowRow(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            PanelTitle(name)
            if (field.text.trim().toString() != saved) {
                val save = {
                    onSave(field.text.toString())
                    focus.clearFocus()
                }
                TextButton(save) { Text(stringResource(R.string.notes_save)) }
            }
        }
        OutlinedTextField(
            state = field,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = name },
            placeholder = { Text(stringResource(R.string.notes_hint)) },
            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 3, maxHeightInLines = 8),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
        )
    }
}

private val NUMBER_WIDTH = 96.dp
private const val LONGEST_NUMBER = 5
