package app.aaru.feature.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.CompactOutlineButton
import app.aaru.design.Owl
import app.aaru.design.R as Design
import app.aaru.design.ToastHost
import app.aaru.shelf.AiSharingAsk

/** One chat with Aaru: who it is, the turns, and the field. It grows with the answer, and then the turns scroll. */
@Composable
internal fun AssistantCard(
    state: CardState,
    on: CardCallbacks,
    modifier: Modifier = Modifier,
    chats: CardChats = CardChats(),
    toasts: SnackbarHostState = remember { SnackbarHostState() },
    level: () -> Float = { 0f },
    opensTalking: Boolean = false
) = Box(
    modifier.fillMaxWidth().imePadding().takesFiles(
        !chats.isListed && state.takesFiles,
        on.composer.files.onDropped
    )
) {
    Column {
        val rest = Modifier.weight(1f, fill = false)
        Header(state, chats.isListed, on)
        if (chats.isListed) {
            ChatsPanel(chats, on.chats, rest)
        } else if (state.asksSharing) {
            AiSharingAsk(state.asking, on.sharing.onAllow, on.sharing.onNotNow, rest)
        } else {
            Turns(state, on.parts, rest)
            HorizontalDivider(color = AaruTheme.colors.line)
            if (state.needsSharing) {
                SharingOff(on.sharing.onReview)
            } else {
                Composer(state, on.composer, level, opensTalking)
            }
        }
    }
    // In the card: the app's own toasts are under the sheet.
    ToastHost(toasts, Modifier.align(Alignment.TopCenter))
}

@Composable
private fun Header(state: CardState, isListed: Boolean, on: CardCallbacks) = Row(
    Modifier
        .fillMaxWidth()
        .padding(start = AaruSpace.large, end = AaruSpace.xsmall),
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
    verticalAlignment = Alignment.CenterVertically
) {
    Owl(
        Modifier
            .height(32.dp)
            .clearAndSetSemantics { }
    )
    Text(
        stringResource(R.string.assistant_name),
        Modifier
            .weight(1f)
            .semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1
    )
    IconButton({ on.chats.onList(!isListed) }) {
        Icon(
            painterResource(if (isListed) Design.drawable.ic_back else Design.drawable.ic_chats),
            stringResource(if (isListed) R.string.chats_back else R.string.chats_list)
        )
    }
    if (state.chat.turns.isNotEmpty()) {
        IconButton(on.onNewChat) {
            Icon(painterResource(Design.drawable.ic_new_chat), stringResource(R.string.assistant_new_chat))
        }
    }
    if (state.voice.isOn) Mute(state.voice.isMuted, on.composer.voice.onMuted)
    IconButton(on.onClose) {
        Icon(painterResource(Design.drawable.ic_close), stringResource(R.string.assistant_close))
    }
}

/** Replies to spoken questions are read aloud, or not. */
@Composable
private fun Mute(isMuted: Boolean, onMuted: (Boolean) -> Unit) = IconButton({ onMuted(!isMuted) }) {
    Icon(
        painterResource(if (isMuted) Design.drawable.ic_sound_off else Design.drawable.ic_sound_on),
        stringResource(if (isMuted) R.string.assistant_unmute else R.string.assistant_mute)
    )
}

@Composable
private fun Turns(state: CardState, on: PartCallbacks, modifier: Modifier = Modifier) = Column(
    modifier
        .fillMaxWidth()
        .verticalScroll(rememberPinnedScroll(state.chat.turns.size))
        .padding(horizontal = AaruSpace.large)
        .padding(top = AaruSpace.xsmall, bottom = AaruSpace.medium),
    verticalArrangement = Arrangement.spacedBy(AaruSpace.xlarge)
) {
    if (state.chat.turns.isEmpty()) Text(stringResource(R.string.assistant_empty), color = AaruTheme.colors.muted)
    state.chat.turns.forEach { Turn(it) { TurnParts(it, state, on) } }
}

@Composable
private fun SharingOff(onReview: () -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .padding(horizontal = AaruSpace.large, vertical = AaruSpace.small),
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    Text(stringResource(R.string.assistant_sharing_off), Modifier.weight(1f), color = AaruTheme.colors.muted)
    CompactOutlineButton(onReview) { Text(stringResource(R.string.assistant_sharing_review)) }
}
