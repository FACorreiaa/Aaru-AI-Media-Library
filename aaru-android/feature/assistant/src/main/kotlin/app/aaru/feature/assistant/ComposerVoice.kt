package app.aaru.feature.assistant

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aaru.data.assistant.ChatFileProblem
import app.aaru.data.voice.VoiceProblem
import app.aaru.data.voice.VoiceState.Phase
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.R as Design
import app.aaru.shelf.failureWords

/** One line above the field: the question is too long, or why a spoken one was not asked or a file not taken. */
@Composable
internal fun ComposerProblem(tooLong: Boolean, problem: VoiceProblem?, file: ChatFileProblem?, onSettings: () -> Unit) {
    val words = when {
        tooLong -> stringResource(R.string.assistant_too_long)
        problem != null -> problem.words()
        file != null -> file.words()
        else -> return
    }
    Column {
        Text(
            words,
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = AaruTheme.colors.muted,
            style = MaterialTheme.typography.bodyMedium
        )
        if (!tooLong && problem == VoiceProblem.NotAllowed) {
            TextButton(onSettings) { Text(stringResource(R.string.assistant_open_settings)) }
        }
    }
}

@Composable
private fun VoiceProblem.words(): String = when (this) {
    VoiceProblem.NotAllowed -> stringResource(R.string.assistant_microphone_denied)
    VoiceProblem.NoMicrophone -> stringResource(R.string.assistant_no_microphone)
    VoiceProblem.NotHeard -> stringResource(R.string.assistant_not_heard)
    VoiceProblem.TooLong -> stringResource(R.string.assistant_spoke_too_long)
    VoiceProblem.TooMany -> stringResource(R.string.assistant_spoke_too_often)
    VoiceProblem.Off -> stringResource(R.string.assistant_voice_off)
    is VoiceProblem.Failed -> failureWords(why)
}

/** Talk, and then stop and send. */
@Composable
internal fun Microphone(isListening: Boolean, enabled: Boolean, on: VoiceCallbacks) =
    IconButton(if (isListening) on.onDone else on.onTalk, Modifier.padding(bottom = AaruSpace.xsmall), enabled) {
        if (isListening) {
            Icon(
                painterResource(Design.drawable.ic_stop),
                stringResource(R.string.assistant_stop_and_send),
                tint = MaterialTheme.colorScheme.primary
            )
        } else {
            Icon(painterResource(Design.drawable.ic_mic), stringResource(Design.string.talk_to_aaru))
        }
    }

/** In the field's place while the microphone is on, and while the recording becomes words. */
@Composable
internal fun Speaking(phase: Phase, level: () -> Float, modifier: Modifier = Modifier) =
    if (phase == Phase.Listening) Listening(level, modifier) else ReadingSpeech(modifier)

/** Not said aloud by TalkBack, which the microphone would hear. */
@Composable
private fun Listening(level: () -> Float, modifier: Modifier = Modifier) = InPlaceOfField(modifier) {
    Text(stringResource(R.string.assistant_listening))
    Meter(level, Modifier.weight(1f))
}

@Composable
private fun ReadingSpeech(modifier: Modifier = Modifier) = InPlaceOfField(modifier) {
    CircularProgressIndicator(Modifier.size(20.dp).clearAndSetSemantics { }, strokeWidth = 2.dp)
    Text(stringResource(R.string.assistant_reading_speech), color = AaruTheme.colors.muted)
}

@Composable
private fun InPlaceOfField(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(
    modifier
        .heightIn(min = 56.dp)
        .border(1.dp, AaruTheme.colors.line, MaterialTheme.shapes.large)
        .padding(horizontal = AaruSpace.large, vertical = AaruSpace.small),
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
    verticalAlignment = Alignment.CenterVertically,
    content = content
)

/** How loud the microphone hears. It says something, so it also moves, in steps, where animations are off. */
@Composable
private fun Meter(level: () -> Float, modifier: Modifier = Modifier) {
    val step = tween<Float>(STEP_MILLIS, easing = LinearEasing)
    val heard by animateFloatAsState(level().coerceAtLeast(LEAST), step, label = "level")
    Box(
        modifier
            .height(6.dp)
            .clip(CircleShape)
            .background(AaruTheme.colors.line)
            .clearAndSetSemantics { }
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(heard)
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}

private const val LEAST = 0.02f
private const val STEP_MILLIS = 100
