package app.aaru.data.concerts

import app.aaru.api.generated.models.ArtistConcerts
import app.aaru.api.generated.models.Concert
import app.aaru.api.generated.models.ConcertPerformer
import app.aaru.api.generated.models.ConcertPlace
import app.aaru.api.generated.models.ConcertPlaceSetting
import app.aaru.data.CallResult
import app.aaru.rules.ConcertSearch
import kotlinx.coroutines.flow.StateFlow

/** Concerts from the provider (MUS-003, MUS-010). Tickets are sold there, never here. */
public interface Concerts {
    /** The saved city, and whether this server has concerts. Null until it has said. */
    public val setting: StateFlow<ConcertPlaceSetting?>

    /** Reads [setting] again. */
    public suspend fun look(): CallResult<Unit>

    /** What is coming up by the artists of the user's albums. */
    public suspend fun ofArtists(): CallResult<ArtistConcerts>

    /** A page of what [search] finds, from 1. */
    public suspend fun find(search: ConcertSearch, page: Int): CallResult<ConcertsFound>

    /** Who the provider knows by [name], best first. */
    public suspend fun performers(name: String): CallResult<List<ConcertPerformer>>

    /** The cities that [typed] may mean, best first. */
    public suspend fun places(typed: String): CallResult<List<ConcertPlace>>

    /** Keeps [place] as the one city to look around. */
    public suspend fun save(place: ConcertPlace): CallResult<Unit>

    /** Forgets the saved city. */
    public suspend fun forget(): CallResult<Unit>
}

public sealed interface ConcertsFound {
    /** @property silent the provider did not answer, which is not the same as nothing on. */
    public data class Page(val concerts: List<Concert>, val hasMore: Boolean, val silent: Boolean) : ConcertsFound

    /** There is no city to look around. */
    public data object NoPlace : ConcertsFound
}
