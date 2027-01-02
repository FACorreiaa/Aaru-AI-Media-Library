package app.aaru.feature.assistant

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.data.assistant.ChatsState
import app.aaru.design.AaruSpace
import app.aaru.design.LoadFailed
import app.aaru.design.OwlMessage
import app.aaru.design.PageBar
import java.time.Instant
import java.util.UUID

/** Every chat with Aaru, from Your data (ASK-011). [onOpen] leads to one to read; the card is where it goes on. */
@Composable
public fun ChatsRoute(onBack: () -> Unit, onOpen: (UUID) -> Unit, modifier: Modifier = Modifier) {
    val model = hiltViewModel<ChatsViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { model.refresh() }
    val now = remember(state.chats) { Instant.now() }
    val on = remember(model, onOpen) {
        ChatsCallbacks(onRefresh = model::refresh, onMore = model::more, onOpen = onOpen, onDelete = model::delete)
    }
    ChatsScreen(state, now, onBack, on, modifier)
}

@Composable
internal fun ChatsScreen(
    state: ChatsState,
    now: Instant,
    onBack: () -> Unit,
    on: ChatsCallbacks,
    modifier: Modifier = Modifier
) = Scaffold(
    modifier,
    topBar = { PageBar(stringResource(R.string.chats), onBack) },
    contentWindowInsets = WindowInsets()
) { inside ->
    Box(Modifier.padding(inside).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val problem = state.problem
        when {
            state.chats == null && problem != null ->
                LoadFailed(stringResource(R.string.chats_failed), words(problem), on.onRefresh)

            state.chats == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))

            state.chats.isNullOrEmpty() && state.next == null ->
                OwlMessage(stringResource(R.string.chats_none_title), stringResource(R.string.chats_none_body))

            else -> Column(Modifier.widthIn(max = WIDEST).fillMaxWidth()) {
                problem?.let {
                    val inset = Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.small)
                    Note(words(it), inset, isFault = true)
                }
                ChatList(state, now, on, Modifier.weight(1f))
            }
        }
    }
}

internal val WIDEST = 720.dp
