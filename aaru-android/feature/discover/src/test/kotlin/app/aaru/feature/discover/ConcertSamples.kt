package app.aaru.feature.discover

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
import app.aaru.rules.ConcertPoint
import app.aaru.rules.ConcertSearch
import java.math.BigDecimal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal val lisboa =
    ConcertPlace("Lisboa", BigDecimal("38.72"), BigDecimal("-9.14"), region = "Lisbon", country = "Portugal")
internal val porto = ConcertPlace("Porto", BigDecimal("41.15"), BigDecimal("-8.61"), country = "Portugal")
internal val here = ConcertPoint.of(52.52, 13.4)

internal fun concert(id: String, name: String, date: String, time: String? = "21:00", km: String? = "3.4") = Concert(
    id,
    name,
    listOf(name),
    date,
    "https://www.ticketmaster.pt/event/$id",
    localTime = time,
    venue = "MEO Arena",
    city = "Lisboa",
    distanceKm = km?.toBigDecimal()
)

internal val radiohead = concert("E1", "Radiohead", "2026-11-02")
internal val lorde = concert("E2", "Lorde", "2027-01-09", time = null)
internal val rosalia = concert("E3", "Rosalía", "2027-02-14", km = "12")
internal val performers = listOf(ConcertPerformer("K1", "Lorde"), ConcertPerformer("K2", "Lorde Tribute"))
internal val tours = ArtistConcerts(listOf(radiohead.copy(distanceKm = null)), matched = 12, pending = 3, false)

/** The page as it is once everything came. */
internal fun concerts(list: ConcertList = ConcertList.Listed(listOf(radiohead, lorde, rosalia), hasMore = true)) =
    ConcertsState(available = true, place = lisboa, artists = ArtistsState(tours), list = list)

/** Notes what it was asked. A search waits for [gate], and everything fails with [failure] while there is one. */
internal class FakeConcerts(place: ConcertPlace? = lisboa) : Concerts {
    override val setting = MutableStateFlow<ConcertPlaceSetting?>(ConcertPlaceSetting(available = true, place))
    val asked = mutableListOf<String>()
    var gate = CompletableDeferred(Unit)
    var failure: CallResult.Failure? = null
    var sent: (ConcertSearch, Int) -> ConcertsFound =
        { _, page -> ConcertsFound.Page(listOf(radiohead, lorde), hasMore = page < 3, silent = false) }
    var known = performers
    var cities = listOf(lisboa, porto)

    private suspend fun <T> read(what: String, value: () -> T): CallResult<T> {
        asked += what
        gate.await()
        return failure ?: CallResult.Done(value())
    }

    override suspend fun look(): CallResult<Unit> = CallResult.Done(Unit).also { asked += "look" }

    override suspend fun ofArtists(): CallResult<ArtistConcerts> = read("artists") { tours }

    override suspend fun find(search: ConcertSearch, page: Int): CallResult<ConcertsFound> = search.run {
        val whose = artist?.run { " of $name ${id ?: "by name"}" }.orEmpty()
        val where = if (isAnywhere) "anywhere" else "${radius.km} km around ${if (point == null) "the city" else "me"}"
        read("page $page$whose $where") { sent(search, page) }
    }

    override suspend fun performers(name: String): CallResult<List<ConcertPerformer>> =
        read("performers $name") { known }

    override suspend fun places(typed: String): CallResult<List<ConcertPlace>> = read("places $typed") { cities }

    override suspend fun save(place: ConcertPlace): CallResult<Unit> = read("save ${place.name}") {
        setting.update { it?.copy(place = place) }
    }

    override suspend fun forget(): CallResult<Unit> = read("forget") { setting.update { it?.copy(place = null) } }
}

internal class FakeWhereabouts(var answer: Whereabout = Whereabout.Around(here)) : Whereabouts {
    override suspend fun once(): Whereabout = answer
}
