package app.aaru.feature.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.aaru.api.ChatProblem
import app.aaru.api.ChatReply
import app.aaru.data.assistant.Asked
import app.aaru.design.AaruAlpha
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.R as Design
import app.aaru.rules.InlineMarks
import app.aaru.rules.Marked

/** What was asked, then the answer as far as it has come, with its [parts] under the words. */
@Composable
internal fun Turn(asked: Asked, parts: @Composable () -> Unit) = Column(
    Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(AaruSpace.small)
) {
    val reply = asked.reply
    Question(asked, Modifier.align(Alignment.End).padding(start = AaruSpace.block))
    if (reply.text.isNotEmpty()) {
        val tint = AaruTheme.colors.ink.copy(alpha = AaruAlpha.tint)
        val words = remember(reply.text, tint) { styled(reply.text, tint) }
        SelectionContainer { Text(words, style = MaterialTheme.typography.bodyLarge) }
    }
    reply.doing()?.let { Note(it) }
    parts()
    reply.problem?.let { Note(words(it), isFault = reply.state !in NO_FAULT) }
}

/** Its words, which there may be none of, and the names of its files. */
@Composable
private fun Question(asked: Asked, modifier: Modifier = Modifier) = Column(
    modifier,
    verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall),
    horizontalAlignment = Alignment.End
) {
    if (asked.question.isNotEmpty()) {
        SelectionContainer {
            Text(
                asked.question,
                Modifier
                    .background(AaruTheme.colors.accent.copy(alpha = AaruAlpha.wash), MaterialTheme.shapes.large)
                    .padding(horizontal = AaruSpace.medium, vertical = AaruSpace.small)
            )
        }
    }
    asked.files.forEach { name ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.xsmall),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(Design.drawable.ic_attach), null, Modifier.size(16.dp), AaruTheme.colors.muted)
            Text(
                name,
                color = AaruTheme.colors.muted,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis
            )
        }
    }
}

/** The server's line while it works, and before its first one that Aaru is thinking. */
@Composable
private fun ChatReply.doing(): String? = status
    ?: stringResource(R.string.assistant_thinking).takeIf { state == ChatReply.State.Working && text.isEmpty() }

@Composable
internal fun Note(words: String, modifier: Modifier = Modifier, isFault: Boolean = false) = Text(
    words,
    modifier.semantics { liveRegion = LiveRegionMode.Polite },
    color = if (isFault) AaruTheme.colors.danger else AaruTheme.colors.muted,
    style = MaterialTheme.typography.bodyMedium
)

@Composable
internal fun words(problem: ChatProblem): String = when (problem) {
    is ChatProblem.Said -> problem.message
    ChatProblem.Unreachable -> stringResource(Design.string.offline)
    ChatProblem.CutOff -> stringResource(R.string.assistant_cut_off)
    ChatProblem.Busy -> stringResource(R.string.assistant_busy)
    ChatProblem.FilesGone -> stringResource(R.string.assistant_files_gone)
    ChatProblem.NotFinished -> stringResource(R.string.chat_not_finished)
    ChatProblem.StoppedEarly -> stringResource(R.string.chat_stopped_early)
}

/** "Aaru is resting", or an old answer that somebody stopped. */
private val NO_FAULT = setOf(ChatReply.State.Stopped, ChatReply.State.Cancelled)

private fun styled(markdown: String, tint: Color): AnnotatedString = buildAnnotatedString {
    InlineMarks.read(markdown).forEach { part ->
        when (part.look) {
            Marked.Look.Plain -> append(part.text)
            Marked.Look.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(part.text) }
            Marked.Look.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(part.text) }
            Marked.Look.Code -> withStyle(SpanStyle(background = tint)) { append(part.text) }
        }
    }
}
