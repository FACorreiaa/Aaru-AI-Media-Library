package app.aaru.feature.assistant

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.ChatSummary
import app.aaru.data.CallResult
import app.aaru.data.assistant.ChatWork
import app.aaru.data.assistant.ChatsProblem
import app.aaru.data.assistant.ChatsProblem.What
import app.aaru.data.assistant.ChatsState
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.agoWords
import java.time.Instant
import java.util.UUID

/** The user's chats, latest first. A tap opens one, and each can be deleted once the user has said so again. */
@Composable
internal fun ChatList(state: ChatsState, now: Instant, on: ChatsCallbacks, modifier: Modifier = Modifier) {
    var asked by rememberSaveable { mutableStateOf<String?>(null) }
    val chats = state.chats.orEmpty()
    LazyColumn(modifier) {
        items(chats, key = { it.id.toString() }) { chat ->
            ChatRow(chat, now, state.work, { on.onOpen(chat.id) }) { asked = chat.id.toString() }
            HorizontalDivider(Modifier.padding(horizontal = AaruSpace.large), color = AaruTheme.colors.line)
        }
        if (state.next != null) {
            item(key = "more") {
                TextButton(
                    on.onMore,
                    Modifier.padding(horizontal = AaruSpace.xsmall),
                    enabled = !state.isLoading
                ) {
                    Text(stringResource(if (state.isLoading) R.string.chats_loading else R.string.chats_more))
                }
            }
        }
    }
    chats.find { it.id.toString() == asked }?.let { chat ->
        DeleteDialog(
            onDelete = {
                asked = null
                on.onDelete(chat.id)
            },
            onCancel = { asked = null }
        )
    }
}

@Composable
private fun ChatRow(chat: ChatSummary, now: Instant, work: ChatWork?, onOpen: () -> Unit, onDelete: () -> Unit) {
    val title = chat.title ?: stringResource(R.string.chat_untitled)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = work == null, role = Role.Button, onClick = onOpen)
            .heightIn(min = 64.dp)
            .padding(start = AaruSpace.large, end = AaruSpace.xsmall),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            Modifier
                .weight(1f)
                .padding(vertical = AaruSpace.small)
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Muted(agoWords(chat.updatedAt.toInstant(), now))
        }
        when (work) {
            ChatWork.Opening(chat.id) -> Busy(stringResource(R.string.chat_opening))

            ChatWork.Deleting(chat.id) -> Busy(stringResource(Design.string.working))

            else -> IconButton(onDelete, enabled = work == null) {
                Icon(
                    painterResource(Design.drawable.ic_delete),
                    stringResource(R.string.chat_delete_this, title),
                    tint = AaruTheme.colors.muted
                )
            }
        }
    }
}

/** In the place of the button, and as large. */
@Composable
private fun Busy(says: String) = Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
    CircularProgressIndicator(
        Modifier
            .size(24.dp)
            .semantics { contentDescription = says },
        strokeWidth = 2.dp
    )
}

@Composable
private fun DeleteDialog(onDelete: () -> Unit, onCancel: () -> Unit) = AlertDialog(
    onDismissRequest = onCancel,
    title = { Text(stringResource(R.string.chat_delete_ask)) },
    text = { Text(stringResource(R.string.chat_delete_body)) },
    confirmButton = {
        TextButton(onDelete) { Text(stringResource(R.string.chat_delete), color = AaruTheme.colors.danger) }
    },
    dismissButton = { TextButton(onCancel) { Text(stringResource(Design.string.cancel)) } }
)

/** The server's own words when it has some. */
@Composable
internal fun words(problem: ChatsProblem): String = when (val why = problem.why) {
    CallResult.Offline -> stringResource(Design.string.offline)

    is CallResult.Refused -> why.message ?: stringResource(
        when (problem.what) {
            What.Load -> R.string.chats_not_loaded
            What.Open -> R.string.chat_not_opened
            What.Delete -> R.string.chat_not_deleted
        }
    )
}

internal class ChatsCallbacks(
    /** The list in place of the card's chat, or back to it. */
    val onList: (Boolean) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onMore: () -> Unit = {},
    val onOpen: (UUID) -> Unit = {},
    val onDelete: (UUID) -> Unit = {}
)
