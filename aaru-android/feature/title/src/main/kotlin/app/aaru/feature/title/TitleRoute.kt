package app.aaru.feature.title

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.data.title.TitleWrite
import app.aaru.rules.watchRegion
import app.aaru.shelf.AddToListSheet
import app.aaru.shelf.AddToListViewModel
import java.util.UUID

/** The page of library item [id]. */
@Composable
public fun TitleRoute(id: UUID, places: TitlePlaces, modifier: Modifier = Modifier) {
    val model = hiltViewModel<TitleViewModel, TitleViewModel.Factory> { it.create(id) }
    val listing = hiltViewModel<AddToListViewModel>()
    val content by model.content.collectAsStateWithLifecycle()
    val room = content as? TitleContent.Room
    val (related, onRelated) = rememberRelated(room?.entry?.title?.id, places)
    val toasts = remember { SnackbarHostState() }
    val browser = LocalUriHandler.current
    val region = watchRegion(LocalLocale.current.platformLocale.country)
    LifecycleEventEffect(Lifecycle.Event.ON_START) { model.refresh(region) }
    ToldToasts(model.told, toasts, model::undo, places.onRemoved)
    TitleScreen(
        content = room?.copy(related = related) ?: content,
        toasts = toasts,
        on = remember(model, listing, browser, places, region, room?.entry?.title?.id) {
            TitleCallbacks(
                onBack = places.onBack,
                onRetry = { model.refresh(region) },
                // A phone with no browser has nowhere to open it.
                ways = WaysOn({ url -> runCatching { browser.openUri(url) } }, onRelated),
                item = ItemCallbacks(
                    onStatus = model::choose,
                    onRate = model::rate,
                    onNote = model::note,
                    onChange = { model.send(TitleWrite.Item(it)) },
                    onList = { model.listable?.let(listing::open) },
                    onRemove = model::remove
                ),
                episodes = EpisodeCallbacks(model::tick, model::mark) { model.mark(season = null) },
                again = AgainCallbacks(model::send, model::showFirst)
            )
        },
        modifier = modifier
    )
    AddToListSheet(listing)
}
