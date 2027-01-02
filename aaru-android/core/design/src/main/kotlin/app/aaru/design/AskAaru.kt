package app.aaru.design

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.UUID

/** Opens the assistant's card over the screen; null while the server has the assistant off. */
public val LocalAskAaru: ProvidableCompositionLocal<((AskedFrom) -> Unit)?> = compositionLocalOf { null }

/**
 * The owl in a screen's top bar (ASK-009), beside Search: a tap to type, and held to talk at once. Not there while
 * there is nobody to ask.
 */
@Composable
public fun AskAaruButton(screen: String, title: UUID? = null) {
    val ask = LocalAskAaru.current ?: return
    val name = stringResource(R.string.ask_aaru)
    // An IconButton in all but the holding, which those do not take.
    Box(
        Modifier
            .minimumInteractiveComponentSize()
            .size(40.dp)
            .clip(CircleShape)
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = stringResource(R.string.talk_to_aaru),
                onLongClick = { ask(AskedFrom(screen, title, aloud = true)) },
                onClick = { ask(AskedFrom(screen, title)) }
            ).semantics { contentDescription = name },
        contentAlignment = Alignment.Center
    ) {
        Owl(
            Modifier
                .height(32.dp)
                .clearAndSetSemantics { }
        )
    }
}

/**
 * What was [typed] to find something, offered to Aaru as a question exactly as it is (ASK-012). Not there while there
 * is nobody to ask, nor for one letter.
 */
@Composable
public fun AskAaruAbout(typed: String, screen: String, modifier: Modifier = Modifier) {
    val ask = LocalAskAaru.current
    if (ask == null || typed.length < SHORTEST) return
    val keyboard = LocalSoftwareKeyboardController.current
    TextButton(
        onClick = {
            // The answer comes where the keyboard is.
            keyboard?.hide()
            ask(AskedFrom(screen, question = typed))
        },
        modifier = modifier
    ) {
        Icon(painterResource(R.drawable.ic_chats), contentDescription = null, Modifier.padding(end = AaruSpace.small))
        Text(
            stringResource(R.string.ask_aaru_about, typed),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private const val SHORTEST = 2
