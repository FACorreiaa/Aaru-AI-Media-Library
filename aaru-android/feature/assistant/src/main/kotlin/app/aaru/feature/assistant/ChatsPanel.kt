package app.aaru.feature.assistant

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.aaru.design.AaruSpace
import app.aaru.design.Muted
import app.aaru.design.R as Design

/** The list in the card (ASK-011): a tap puts a chat in it, where the next question goes on with that one. */
@Composable
internal fun ChatsPanel(chats: CardChats, on: ChatsCallbacks, modifier: Modifier = Modifier) =
    Column(modifier.fillMaxWidth().padding(bottom = AaruSpace.medium)) {
        val inset = Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.small)
        val state = chats.state
        Text(
            stringResource(R.string.chats_yours),
            inset.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        state.problem?.let { Note(words(it), inset, isFault = true) }
        when {
            state.chats == null && state.problem != null ->
                TextButton(on.onRefresh, Modifier.padding(horizontal = AaruSpace.xsmall)) {
                    Text(stringResource(Design.string.try_again))
                }

            state.chats == null -> Box(Modifier.fillMaxWidth().padding(AaruSpace.large), Alignment.Center) {
                CircularProgressIndicator()
            }

            state.chats.isNullOrEmpty() && state.next == null -> Muted(stringResource(R.string.chats_none), inset)

            else -> ChatList(state, chats.now, on, Modifier.weight(1f, fill = false))
        }
    }
