package app.aaru.feature.discover

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.ArtistConcerts
import app.aaru.api.generated.models.Concert
import app.aaru.api.generated.models.ConcertPerformer
import app.aaru.api.generated.models.ConcertPlace
import app.aaru.api.generated.models.ConcertPlaceSetting
import app.aaru.data.CallResult
import app.aaru.data.concerts.Concerts
import app.aaru.data.concerts.ConcertsFound
import app.aaru.data.concerts.Whereabout
import app.aaru.data.concerts.Whereabouts
import app.aaru.rules.ConcertArtist
import app.aaru.rules.ConcertRadius
import app.aaru.rules.ConcertSearch
import app.aaru.rules.searchable
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/**
 * Music's concerts.
 *
 * @property available whether this server has them. Until it says so there is no such view.
 * @property place the saved city.
 * @property picks who a typed name may be, in place of the list until one is picked.
 */
internal data class ConcertsState(
    val available: Boolean = false,
    val place: ConcertPlace? = null,
    val search: ConcertSearch = ConcertSearch(),
    val artists: ArtistsState = ArtistsState(),
    val picks: Picks? = null,
    val list: ConcertList = ConcertList.Loading,
    val locating: Boolean = false,
    val refreshing: Boolean = false
)

/** What the user's own artists have coming up: null until it came. */
internal data class ArtistsState(val concerts: ArtistConcerts? = null, val failed: Boolean = false)

/** The [performers] called [name], null while they are looked for. */
internal data class Picks(val name: String, val performers: List<ConcertPerformer>? = null)

internal sealed interface ConcertList {
    data object Loading : ConcertList

    data object NoPlace : ConcertList

    data object Failed : ConcertList

    /** @property silent the provider did not answer. */
    data class Listed(
        val concerts: List<Concert>,
        val hasMore: Boolean = false,
        val silent: Boolean = false,
        val pages: Int = 1,
        val loadingMore: Boolean = false
    ) : ConcertList
}

internal enum class ConcertProblem { NotAllowed, NotFound, NotLoaded, NoMore }

@HiltViewModel
internal class ConcertsViewModel @Inject constructor(
    private val concerts: Concerts,
    private val whereabouts: Whereabouts
) : ViewModel() {
    /** The artist's name. Only a submitted one is searched for: each search spends the provider's day. */
    val words = TextFieldState()

    private val held = MutableStateFlow(ConcertsState())
    val state: StateFlow<ConcertsState> = combine(held, concerts.setting) { held, setting -> held.with(setting) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, held.value.with(concerts.setting.value))

    private val went = Channel<ConcertProblem>(Channel.BUFFERED)
    val problems: Flow<ConcertProblem> = went.receiveAsFlow()

    /** What the list was asked for with. Another place, radius or artist asks again. */
    private data class Asked(val search: ConcertSearch, val place: ConcertPlace?)

    private var asked: Asked? = null
    private var listing: Job? = null
    private var touring: Job? = null
    private var looking: Job? = null

    init {
        viewModelScope.launch {
            snapshotFlow { words.text.isEmpty() }.collect { if (it) clear() }
        }
    }

    /** While the page is on screen. The city may have been changed somewhere else since. */
    suspend fun follow(): Unit = coroutineScope {
        launch { concerts.look() }
        concerts.setting.collect {
            if (it?.available == true) {
                readArtists()
                list()
            }
        }
    }

    fun refresh() {
        if (held.value.refreshing) return
        held.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            concerts.look()
            readArtists(again = true)
            list(again = true)
            joinAll(*listOfNotNull(touring, listing).toTypedArray())
            held.update { it.copy(refreshing = false) }
        }
    }

    fun readArtists(again: Boolean = false) {
        if (touring?.isActive == true || (!again && held.value.artists.concerts != null)) return
        held.update { it.copy(artists = it.artists.copy(failed = false)) }
        touring = viewModelScope.launch {
            val answer = concerts.ofArtists()
            held.update {
                it.copy(
                    artists = when (answer) {
                        is CallResult.Done -> ArtistsState(answer.value)
                        is CallResult.Failure -> it.artists.copy(failed = it.artists.concerts == null)
                    }
                )
            }
        }
    }

    /** Lists what is asked for now, unless it is there already. */
    fun list(again: Boolean = false) {
        val setting = concerts.setting.value?.takeIf { it.available } ?: return
        val search = held.value.search
        val now = Asked(search, setting.place.takeIf { search.point == null })
        if (now == asked && !again) return
        listing?.cancel()
        val stays = (held.value.list as? ConcertList.Listed)?.takeIf { now == asked }?.copy(loadingMore = false)
        asked = now
        if (now.place == null && search.point == null && !search.isAnywhere) {
            held.update { it.copy(list = ConcertList.NoPlace) }
            return
        }
        held.update { it.copy(list = stays ?: ConcertList.Loading) }
        listing = viewModelScope.launch {
            val came = when (val answer = concerts.find(search, page = 1)) {
                is CallResult.Done -> answer.value.list()

                is CallResult.Failure -> {
                    asked = null
                    if (stays != null) went.trySend(ConcertProblem.NotLoaded)
                    stays ?: ConcertList.Failed
                }
            }
            held.update { it.copy(list = came) }
        }
    }

    fun more() {
        val listed = held.value.list as? ConcertList.Listed ?: return
        // While the list is read again, what comes under it is not known yet.
        if (listing?.isActive == true || !listed.hasMore) return
        held.update { it.copy(list = listed.copy(loadingMore = true)) }
        // Another search cancels it, so its page never lands under what was asked for since.
        listing = viewModelScope.launch {
            val next = (concerts.find(held.value.search, listed.pages + 1) as? CallResult.Done)?.value
            if (next is ConcertsFound.Page && !next.silent) {
                held.update { it.copy(list = listed + next) }
            } else {
                held.update { it.copy(list = listed) }
                went.trySend(ConcertProblem.NoMore)
            }
        }
    }

    fun within(radius: ConcertRadius) = ask { it.copy(radius = radius) }

    fun anywhere(anywhere: Boolean) = ask { it.copy(anywhere = anywhere) }

    fun useSavedPlace() = ask { it.copy(point = null) }

    /** One rough look at where the user is, for this visit only. */
    fun useMyLocation() {
        if (held.value.locating) return
        held.update { it.copy(locating = true) }
        viewModelScope.launch {
            val found = whereabouts.once()
            held.update { it.copy(locating = false) }
            when (found) {
                is Whereabout.Around -> ask { it.copy(point = found.point) }
                Whereabout.NotAllowed -> notAllowed()
                Whereabout.Unknown -> went.trySend(ConcertProblem.NotFound)
            }
        }
    }

    /** The user said no to the system's question. */
    fun notAllowed() {
        went.trySend(ConcertProblem.NotAllowed)
    }

    /** Offers who the typed name may be. With nobody to offer, it lists every event with the name in it. */
    fun search() {
        val name = searchable(words.text.toString()) ?: return
        looking?.cancel()
        held.update { it.copy(picks = Picks(name)) }
        looking = viewModelScope.launch {
            val found = (concerts.performers(name) as? CallResult.Done)?.value.orEmpty()
            if (found.isEmpty()) pickAll(name) else held.update { it.copy(picks = Picks(name, found)) }
        }
    }

    fun pick(performer: ConcertPerformer) {
        words.setTextAndPlaceCursorAtEnd(performer.name)
        narrow(ConcertArtist(performer.name, performer.id))
    }

    fun pickAll(name: String) = narrow(ConcertArtist(name))

    /** The name was cleared: back to everything around. */
    private fun clear() {
        looking?.cancel()
        narrow(null)
    }

    private fun narrow(artist: ConcertArtist?) {
        held.update { it.copy(picks = null) }
        ask { it.copy(artist = artist) }
    }

    private fun ask(change: (ConcertSearch) -> ConcertSearch) {
        held.update { it.copy(search = change(it.search)) }
        list()
    }
}

private fun ConcertsState.with(setting: ConcertPlaceSetting?) =
    copy(available = setting?.available == true, place = setting?.place)

private fun ConcertsFound.list(): ConcertList = when (this) {
    ConcertsFound.NoPlace -> ConcertList.NoPlace
    is ConcertsFound.Page -> ConcertList.Listed(concerts.distinctBy { it.id }, hasMore, silent)
}

private operator fun ConcertList.Listed.plus(next: ConcertsFound.Page) = copy(
    concerts = (concerts + next.concerts).distinctBy { it.id },
    hasMore = next.hasMore,
    pages = pages + 1,
    loadingMore = false
)
