package app.aaru.data.concerts

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.ArtistConcerts
import app.aaru.api.generated.models.ConcertPerformer
import app.aaru.api.generated.models.ConcertPerformerRequest
import app.aaru.api.generated.models.ConcertPlace
import app.aaru.api.generated.models.ConcertPlaceSetting
import app.aaru.api.generated.models.ConcertSearchRequest
import app.aaru.api.generated.models.ConcertSearchScope
import app.aaru.api.generated.models.ConcertsNearRequest
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.library.ShelfWrites
import app.aaru.data.session.SessionScoped
import app.aaru.rules.ConcertArtist
import app.aaru.rules.ConcertRadius
import app.aaru.rules.ConcertSearch
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The setting in memory only. One for the app, so a city shows wherever it was chosen. */
@Singleton
internal class ConcertRepository @Inject constructor(private val api: DefaultApi, private val writes: ShelfWrites) :
    Concerts,
    SessionScoped {
    private val held = MutableStateFlow<ConcertPlaceSetting?>(null)
    override val setting: StateFlow<ConcertPlaceSetting?> = held.asStateFlow()

    /** Counts what made an answer still on its way wrong: a city saved or removed, or a sign-out. */
    private var changes = 0

    override suspend fun look(): CallResult<Unit> {
        val before = now()
        return call({ api.getConcertPlace() }) { it.body() }.keep(before)
    }

    override suspend fun ofArtists(): CallResult<ArtistConcerts> = call({ api.getArtistConcerts() }) { it.body() }

    override suspend fun find(search: ConcertSearch, page: Int): CallResult<ConcertsFound> =
        search.artist?.let { find(it, search, page) } ?: call(
            { api.getConcertsNear(search.near(page)) },
            refused = { noPlace(it.code) }
        ) { answer -> answer.body()?.run { ConcertsFound.Page(items, hasMore, unavailable) } }

    private suspend fun find(artist: ConcertArtist, search: ConcertSearch, page: Int): CallResult<ConcertsFound> = call(
        { api.searchConcerts(search.of(artist, page)) },
        refused = { noPlace(it.code) }
    ) { answer -> answer.body()?.run { ConcertsFound.Page(items, hasMore, unavailable) } }

    override suspend fun performers(name: String): CallResult<List<ConcertPerformer>> =
        call({ api.searchConcertPerformers(ConcertPerformerRequest(name)) }) { it.body()?.items }

    override suspend fun places(typed: String): CallResult<List<ConcertPlace>> =
        call({ api.searchConcertPlaces(typed) }) { it.body()?.items }

    override suspend fun save(place: ConcertPlace): CallResult<Unit> = writes.outlivingTheScreen {
        val before = changed()
        call({ api.saveConcertPlace(place) }) { it.body() }.keep(before)
    }

    override suspend fun forget(): CallResult<Unit> = writes.outlivingTheScreen {
        val before = changed()
        when (val answer = call({ api.deleteConcertPlace() }) { }) {
            is CallResult.Done -> CallResult.Done(held.value?.copy(place = null)).keep(before)
            is CallResult.Failure -> answer
        }
    }

    override fun reset() {
        synchronized(held) {
            changes++
            held.value = null
        }
    }

    private fun now(): Int = synchronized(held) { changes }

    private fun changed(): Int = synchronized(held) { ++changes }

    private fun CallResult<ConcertPlaceSetting?>.keep(asked: Int): CallResult<Unit> = when (this) {
        is CallResult.Failure -> this

        is CallResult.Done -> {
            synchronized(held) { if (asked == changes) held.value = value }
            CallResult.Done(Unit)
        }
    }
}

private fun noPlace(code: String): ConcertsFound? = ConcertsFound.NoPlace.takeIf { code == "no_place" }

private fun ConcertSearch.near(page: Int) = ConcertsNearRequest(
    when (radius) {
        ConcertRadius.Near -> ConcertsNearRequest.RadiusKm._25
        ConcertRadius.Middle -> ConcertsNearRequest.RadiusKm._50
        ConcertRadius.Far -> ConcertsNearRequest.RadiusKm._100
    },
    point?.latitude,
    point?.longitude,
    page
)

private fun ConcertSearch.of(artist: ConcertArtist, page: Int) = ConcertSearchRequest(
    artist.name,
    if (anywhere) ConcertSearchScope.anywhere else ConcertSearchScope.near,
    when (radius) {
        ConcertRadius.Near -> ConcertSearchRequest.RadiusKm._25
        ConcertRadius.Middle -> ConcertSearchRequest.RadiusKm._50
        ConcertRadius.Far -> ConcertSearchRequest.RadiusKm._100
    },
    artist.id,
    point?.latitude,
    point?.longitude,
    page
)
