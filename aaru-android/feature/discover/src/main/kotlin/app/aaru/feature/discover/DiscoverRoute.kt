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
import app.aaru.design.MediaChoice
import app.aaru.rules.MediaKind
import app.aaru.rules.SeasonKind
import app.aaru.rules.pagedKinds
import app.aaru.rules.regionOf
import app.aaru.shelf.AddToListSheet
import app.aaru.shelf.AddToListViewModel
import app.aaru.shelf.CatalogTaps
import app.aaru.shelf.Listable
import app.aaru.shelf.SaidToasts

/** The Explore tab. */
@Composable
public fun DiscoverRoute(places: DiscoverPlaces, modifier: Modifier = Modifier) {
    val model = hiltViewModel<DiscoverViewModel>()
    val onAir = hiltViewModel<OnAirViewModel>()
    val seasons = hiltViewModel<SeasonsViewModel>()
    val listing = hiltViewModel<AddToListViewModel>()
    val sports = hiltViewModel<SportsHereViewModel>()
    val today by model.today.collectAsStateWithLifecycle()
    val known by model.known.collectAsStateWithLifecycle()
    val guide by onAir.state.collectAsStateWithLifecycle()
    val season by seasons.state.collectAsStateWithLifecycle()
    val hasSports by sports.hasSports.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    val browser = LocalUriHandler.current
    val region = regionOf(LocalLocale.current.platformLocale)
    var section by rememberSaveable { mutableStateOf(DiscoverSection.Today) }
    var kind by rememberSaveable { mutableStateOf<MediaKind?>(null) }
    val show = { next: DiscoverSection ->
        if (next != DiscoverSection.Today) kind = null
        section = next
    }
    LaunchedEffect(sports) { sports.look() }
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
        state = DiscoverState(today, guide, season, known, kind, hasSports),
        toasts = toasts,
        on = remember(model, onAir, seasons, listing, places, browser, region) {
            DiscoverCallbacks(
                onSection = show,
                onSearch = places.onSearch,
                cards = CatalogTaps(places.onOpen, places.onHit, model::add) { listing.open(Listable(it)) },
                today = TodayCallbacks(
                    onRefresh = model::refresh,
                    onKind = { choice ->
                        val one = choice.kind
                        when {
                            choice == MediaChoice.Sports -> places.onSports()

                            one != null && one in pagedKinds -> places.onKind(one)

                            else -> {
                                kind = one
                                section = DiscoverSection.Today
                            }
                        }
                    },
                    onSeasons = {
                        seasons.choose(SeasonKind.Anime)
                        show(DiscoverSection.Seasons)
                    }
                ),
                onAir = OnAirCallbacks({ onAir.refresh(region) }) { page -> runCatching { browser.openUri(page) } },
                seasons = SeasonCallbacks(seasons::choose, seasons::step, seasons::more, seasons::refresh)
            )
        },
        modifier = modifier
    )
    AddToListSheet(listing)
}
