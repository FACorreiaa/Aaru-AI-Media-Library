package app.aaru.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import app.aaru.design.AaruTheme
import app.aaru.design.R as Design

/** The way to the chats with Aaru, and deleting all of them once the user has said so again. */
@Composable
internal fun ChatsRows(state: DeleteChatsState, onChats: () -> Unit, onDelete: () -> Unit) {
    var asks by rememberSaveable { mutableStateOf(false) }
    OpensRow(stringResource(R.string.your_chats), onChats)
    DoesRow(
        stringResource(R.string.chats_delete),
        onClick = { asks = true },
        color = AaruTheme.colors.danger,
        working = state == DeleteChatsState.Deleting
    )
    when (state) {
        DeleteChatsState.Ready, DeleteChatsState.Deleting -> Unit

        DeleteChatsState.Deleted -> PageNote(stringResource(R.string.chats_deleted), isNews = true)

        is DeleteChatsState.Failed -> PageNote(
            whyNot(stringResource(R.string.chats_not_deleted), state.why),
            color = AaruTheme.colors.danger,
            isNews = true
        )
    }
    PageNote(stringResource(R.string.chats_body))
    if (asks) {
        AskDialog(
            title = stringResource(R.string.chats_ask),
            body = stringResource(R.string.chats_ask_body),
            yes = stringResource(R.string.chats_confirm),
            no = stringResource(Design.string.cancel),
            onYes = {
                asks = false
                onDelete()
            },
            onNo = { asks = false }
        )
    }
}
