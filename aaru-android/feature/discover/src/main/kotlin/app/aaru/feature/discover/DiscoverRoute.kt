package app.aaru.feature.discover

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.rules.SeasonKind
import app.aaru.rules.regionOf
import app.aaru.shelf.AddToListSheet
import app.aaru.shelf.AddToListViewModel
import app.aaru.shelf.CatalogTaps
import app.aaru.shelf.Listable
import app.aaru.shelf.SaidToasts

/** The Discover tab. */
@Composable
public fun DiscoverRoute(places: DiscoverPlaces, modifier: Modifier = Modifier) {
    val model = hiltViewModel<DiscoverViewModel>()
    val onAir = hiltViewModel<OnAirViewModel>()
    val seasons = hiltViewModel<SeasonsViewModel>()
    val listing = hiltViewModel<AddToListViewModel>()
    val today by model.today.collectAsStateWithLifecycle()
    val known by model.known.collectAsStateWithLifecycle()
    val guide by onAir.state.collectAsStateWithLifecycle()
    val season by seasons.state.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    val browser = LocalUriHandler.current
    val region = regionOf(LocalLocale.current.platformLocale)
    var section by rememberSaveable { mutableStateOf(DiscoverSection.Today) }
    LaunchedEffect(section, region) {
        when (section) {
            DiscoverSection.Today -> model.open()
            DiscoverSection.OnAir -> onAir.open(region)
            DiscoverSection.Seasons -> seasons.open()
        }
    }
    SaidToasts(model.said, toasts, model::undo)
    DiscoverScreen(
        section = section,
        state = DiscoverState(today, guide, season, known),
        toasts = toasts,
        on = remember(model, onAir, seasons, listing, places, browser, region) {
            DiscoverCallbacks(
                onSection = { section = it },
                onSearch = places.onSearch,
                cards = CatalogTaps(places.onOpen, places.onHit, model::add) { listing.open(Listable(it)) },
                today = TodayCallbacks(model::refresh) {
                    seasons.choose(SeasonKind.Anime)
                    section = DiscoverSection.Seasons
                },
                onAir = OnAirCallbacks({ onAir.refresh(region) }) { page -> runCatching { browser.openUri(page) } },
                seasons = SeasonCallbacks(seasons::choose, seasons::step, seasons::more, seasons::refresh)
            )
        },
        modifier = modifier
    )
    AddToListSheet(listing)
}
