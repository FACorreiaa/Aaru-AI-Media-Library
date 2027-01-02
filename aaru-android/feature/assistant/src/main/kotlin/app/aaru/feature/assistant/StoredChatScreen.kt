package app.aaru.feature.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.data.CallResult
import app.aaru.data.assistant.Asked
import app.aaru.data.assistant.ChatsProblem
import app.aaru.data.assistant.ChatsProblem.What
import app.aaru.data.assistant.StoredChat
import app.aaru.design.AaruSpace
import app.aaru.design.BETWEEN
import app.aaru.design.LoadFailed
import app.aaru.design.Muted
import app.aaru.design.PageBar
import java.util.UUID

/** One chat from Your data, to read. [onImport] leads to the review of a list Aaru planned in it. */
@Composable
public fun StoredChatRoute(id: UUID, onBack: () -> Unit, onImport: (UUID) -> Unit, modifier: Modifier = Modifier) {
    val model = hiltViewModel<StoredChatViewModel, StoredChatViewModel.Factory> { it.create(id) }
    val state by model.state.collectAsStateWithLifecycle()
    val browser = LocalUriHandler.current
    val on = remember(model, onBack, onImport, browser) {
        // A phone with no browser has nowhere to open a page.
        StoredChatCallbacks(onBack, model::read, onImport) { page -> runCatching { browser.openUri(page) } }
    }
    StoredChatScreen(state, on, modifier)
}

internal class StoredChatCallbacks(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onImport: (UUID) -> Unit = {},
    val onPage: (String) -> Unit = {}
)

@Composable
internal fun StoredChatScreen(state: CallResult<StoredChat>?, on: StoredChatCallbacks, modifier: Modifier = Modifier) {
    val title = (state as? CallResult.Done)?.value?.title ?: stringResource(R.string.chat)
    Scaffold(modifier, topBar = { PageBar(title, on.onBack) }, contentWindowInsets = WindowInsets()) { inside ->
        Box(Modifier.padding(inside).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            when (state) {
                null -> CircularProgressIndicator(Modifier.align(Alignment.Center))

                is CallResult.Done -> Turns(state.value.turns, on)

                is CallResult.Failure -> LoadFailed(
                    stringResource(R.string.chat_failed),
                    words(ChatsProblem(What.Open, state)),
                    on.onRetry
                )
            }
        }
    }
}

@Composable
private fun Turns(turns: List<Asked>, on: StoredChatCallbacks) = LazyColumn(
    Modifier
        .widthIn(max = WIDEST)
        .fillMaxHeight(),
    contentPadding = PaddingValues(AaruSpace.large),
    verticalArrangement = Arrangement.spacedBy(AaruSpace.xlarge)
) {
    items(turns, key = { it.id.toString() }) { Turn(it) { StoredParts(it, on) } }
    item(key = "go on") { Muted(stringResource(R.string.chat_go_on), lines = Int.MAX_VALUE) }
}

/** What came with the words, without what changes the library: that is for the card. */
@Composable
private fun StoredParts(asked: Asked, on: StoredChatCallbacks) {
    val parts = asked.reply.parts
    Sources(parts.sources.orEmpty(), on.onPage)
    val titles = parts.titles.orEmpty()
    if (titles.isNotEmpty()) Muted(titles.joinToString(BETWEEN) { it.title }, lines = Int.MAX_VALUE)
    parts.roadmap?.let { RoadmapCard(it, parts.importId?.let { id -> { on.onImport(id) } }) }
}
