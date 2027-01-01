package app.aaru.feature.title

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.api.generated.models.CatalogHit
import app.aaru.data.CallResult
import app.aaru.design.R as Design
import app.aaru.design.Toast
import app.aaru.design.ToastTone
import app.aaru.design.show
import app.aaru.shelf.AddToListSheet
import app.aaru.shelf.AddToListViewModel
import app.aaru.shelf.Listable
import kotlinx.coroutines.flow.collectLatest

/** The page of a search result. Once it is in the library, its own page is what this shows. */
@Composable
public fun CatalogRoute(hit: CatalogHit, places: TitlePlaces, modifier: Modifier = Modifier) {
    val model = hiltViewModel<CatalogViewModel, CatalogViewModel.Factory> { it.create(hit) }
    val page by model.page.collectAsStateWithLifecycle()
    val item = page.item
    if (item != null) {
        TitleRoute(item, places, modifier)
        return
    }
    val listing = hiltViewModel<AddToListViewModel>()
    val title = page.title?.id
    val (related, onRelated) = rememberRelated(title, places)
    val toasts = remember { SnackbarHostState() }
    val words = LocalResources.current
    LifecycleEventEffect(Lifecycle.Event.ON_START) { model.load() }
    LaunchedEffect(model, toasts, words) {
        model.refused.collectLatest { why ->
            val message = when (why) {
                CallResult.Offline -> words.getString(Design.string.offline)
                is CallResult.Refused -> why.message ?: words.getString(R.string.catalog_not_added, hit.title)
            }
            toasts.show(Toast(message, ToastTone.Problem))
        }
    }
    CatalogScreen(
        page = page.copy(related = related),
        toasts = toasts,
        on = remember(model, listing, places, title) {
            CatalogCallbacks(places.onBack, model::load, model::add, { listing.open(Listable(hit)) }, onRelated)
        },
        modifier = modifier
    )
    AddToListSheet(listing)
}
