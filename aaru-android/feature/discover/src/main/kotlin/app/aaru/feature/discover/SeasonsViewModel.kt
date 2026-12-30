package app.aaru.feature.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.SeasonPage
import app.aaru.data.CallResult
import app.aaru.data.discover.Discover
import app.aaru.rules.SeasonKind
import app.aaru.rules.SeasonOfYear
import app.aaru.rules.key
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What of a season has come: its [pages] in order. */
internal data class Listing(
    val pages: List<SeasonPage> = emptyList(),
    val loading: Boolean = false,
    val problem: CallResult.Failure? = null
) {
    /** Each title once: how popular it is can move one onto the next page between two reads. */
    val titles: List<CatalogHit> by lazy { pages.flatMap { it.items }.distinctBy { it.key } }
    val total: Int? get() = pages.firstOrNull()?.total
    val hasMore: Boolean get() = pages.lastOrNull()?.hasMore == true

    /** The provider did not answer, which is not an empty season. */
    val isUnavailable: Boolean get() = pages.firstOrNull()?.unavailable == true
}

/** Which season, and what of it. Every one seen this visit is in [listings]. */
internal data class SeasonsState(
    val season: SeasonOfYear,
    val today: LocalDate,
    val kind: SeasonKind = SeasonKind.Anime,
    val listings: Map<Pair<SeasonKind, SeasonOfYear>, Listing> = emptyMap()
) {
    val place: Pair<SeasonKind, SeasonOfYear> get() = kind to season
    val listing: Listing get() = listings[place] ?: Listing()

    /** The season [by] from this one, or null where the list ends. */
    fun beside(by: Int): SeasonOfYear? = season.shifted(by).takeIf { it.isListed(today) }

    fun with(place: Pair<SeasonKind, SeasonOfYear>, change: (Listing) -> Listing): SeasonsState =
        copy(listings = listings + (place to change(listings[place] ?: Listing())))
}

/** One season at a time (DISC-002). The pages read stay for the visit, so going back is instant. */
@HiltViewModel
internal class SeasonsViewModel @Inject constructor(private val discover: Discover, clock: Clock) : ViewModel() {
    private val current = MutableStateFlow(
        LocalDate.now(clock).let { today -> SeasonsState(SeasonOfYear.of(today), today) }
    )
    val state: StateFlow<SeasonsState> = current.asStateFlow()
    private var reading: Job? = null

    /** The first page of the season shown, unless it is here. */
    fun open() {
        val listing = current.value.listing
        if (listing.pages.isEmpty() && !listing.loading) read(page = 1)
    }

    fun choose(kind: SeasonKind) = move { it.copy(kind = kind) }

    fun step(by: Int) = move { state -> state.beside(by)?.let { state.copy(season = it) } ?: state }

    /** A season left before it came is not waited for. */
    private fun move(change: (SeasonsState) -> SeasonsState) {
        val from = current.value
        if (change(from) == from) return
        reading?.cancel()
        current.update { state -> change(state.with(state.place) { it.copy(loading = false) }) }
        open()
    }

    /** Reads the season shown again from its start. */
    fun refresh() {
        reading?.cancel()
        read(page = 1)
    }

    fun more() {
        val listing = current.value.listing
        if (listing.hasMore && !listing.loading) read(listing.pages.size + 1)
    }

    private fun read(page: Int) {
        val place = current.value.place
        current.update { state -> state.with(place) { it.copy(loading = true, problem = null) } }
        reading = viewModelScope.launch {
            val (kind, season) = place
            val answer = discover.season(kind, season, page)
            current.update { state ->
                state.with(place) {
                    when (answer) {
                        is CallResult.Done -> Listing(it.pages.take(page - 1) + answer.value)
                        is CallResult.Failure -> it.copy(loading = false, problem = answer)
                    }
                }
            }
        }
    }
}
