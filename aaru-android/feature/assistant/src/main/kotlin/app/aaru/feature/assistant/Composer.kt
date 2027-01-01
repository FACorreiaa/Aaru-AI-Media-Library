package app.aaru.feature.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.aaru.data.voice.VoiceState.Phase
import app.aaru.design.AaruSpace
import app.aaru.design.R as Design

/**
 * The card's foot: type, or tap the microphone and talk. It opens ready to type in, unless it [opensTalking]. A
 * question that is too long stays, so it can be cut down, and so do words typed before talking.
 */
@Composable
internal fun Composer(
    isAnswering: Boolean,
    voice: CardVoice,
    on: CardCallbacks,
    level: () -> Float,
    opensTalking: Boolean
) {
    val words = rememberTextFieldState()
    val phase = voice.state.phase
    val isTyping = phase in TYPING
    val tooLong = isTooLong(words.text.toString())
    var hadFocus by remember { mutableStateOf(opensTalking || !isTyping) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = AaruSpace.medium, end = AaruSpace.small)
            .padding(vertical = AaruSpace.small),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.small)
    ) {
        ComposerProblem(tooLong && isTyping, voice.state.problem, on.voice.onSettings)
        Row(
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
            verticalAlignment = Alignment.Bottom
        ) {
            if (isTyping) {
                Field(words, !hadFocus, { hadFocus = true }, Modifier.weight(1f))
            } else {
                Speaking(phase, level, Modifier.weight(1f))
            }
            if (voice.isOn && phase != Phase.Reading) {
                Microphone(phase == Phase.Listening, phase != Phase.Opening && !isAnswering, on.voice)
            }
            if (isTyping) {
                Send(phase == Phase.Idle && !isAnswering && !tooLong && words.text.isNotBlank()) {
                    if (on.onSend(words.text.toString())) words.clearText()
                }
            }
        }
    }
}

private val TYPING = setOf(Phase.Idle, Phase.Opening)

@Composable
private fun Field(words: TextFieldState, takesFocus: Boolean, onFocused: () -> Unit, modifier: Modifier = Modifier) {
    val field = remember { FocusRequester() }
    val label = stringResource(Design.string.ask_aaru)
    LaunchedEffect(field) {
        if (takesFocus) field.requestFocus()
        onFocused()
    }
    OutlinedTextField(
        words,
        modifier
            .focusRequester(field)
            .semantics { contentDescription = label },
        placeholder = { Text(label) },
        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
        shape = MaterialTheme.shapes.large
    )
}

@Composable
private fun Send(enabled: Boolean, onSend: () -> Unit) =
    FilledIconButton(onSend, Modifier.padding(bottom = AaruSpace.xsmall), enabled = enabled) {
        Icon(painterResource(Design.drawable.ic_send), stringResource(R.string.assistant_send))
    }
