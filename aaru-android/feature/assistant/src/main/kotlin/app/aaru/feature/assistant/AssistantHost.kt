package app.aaru.feature.assistant

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.aaru.api.generated.models.CatalogHit
import app.aaru.design.AskedFrom
import app.aaru.design.LocalAskAaru
import app.aaru.shelf.AddToListSheet
import app.aaru.shelf.AddToListViewModel
import app.aaru.shelf.Listable
import java.util.UUID

/** Gives every screen in [content] its owl while the server has the assistant on, and opens the card over them. */
@Composable
public fun AssistantHost(places: AssistantPlaces, content: @Composable () -> Unit) {
    val listing = hiltViewModel<AddToListViewModel>()
    AssistantHost(places, hiltViewModel(), hiltViewModel(), { listing.open(Listable(it)) }, content)
    // After the card, to be over it.
    AddToListSheet(listing)
}

@Composable
internal fun AssistantHost(
    places: AssistantPlaces,
    model: AssistantViewModel,
    chats: ChatsViewModel,
    onList: (CatalogHit) -> Unit,
    content: @Composable () -> Unit
) {
    val state by model.state.collectAsStateWithLifecycle()
    var from by rememberSaveable(stateSaver = place) { mutableStateOf(null) }
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(model, lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { model.look() } }
    val activity = LocalActivity.current
    // Turning the phone stops the page too, but the user is still there.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) model.talking.leave()
    }
    val ask = remember { { asked: AskedFrom -> from = asked } }
    CompositionLocalProvider(LocalAskAaru provides ask.takeIf { state.chat.isOn }, content = content)
    from?.let { AssistantSheet(model, chats, it, places, onList, onClosed = { from = null }) }
}

/** Without [AskedFrom.aloud] and [AskedFrom.question]: a card that comes back does not listen or ask by itself. */
private val place = listSaver<AskedFrom?, String>(
    save = { from -> from?.let { listOfNotNull(it.screen, it.title?.toString()) }.orEmpty() },
    restore = { saved -> saved.firstOrNull()?.let { AskedFrom(it, saved.getOrNull(1)?.let(UUID::fromString)) } }
)
