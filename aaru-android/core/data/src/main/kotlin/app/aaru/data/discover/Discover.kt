package app.aaru.data.discover

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.DefaultApi.KindGetDiscoverSeason
import app.aaru.api.generated.DefaultApi.SeasonGetDiscoverSeason
import app.aaru.api.generated.models.DiscoverOnAir
import app.aaru.api.generated.models.DiscoverRow
import app.aaru.api.generated.models.SeasonPage
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.home.HomeFeed
import app.aaru.rules.Season
import app.aaru.rules.SeasonKind
import app.aaru.rules.SeasonOfYear
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** What is out there, the same for everyone. */
public interface Discover {
    /** The rows as this device last had them, which Home shows too. Null when it never did. */
    public val rows: Flow<List<DiscoverRow>?>

    /** Reads [rows] again. One that does not come leaves what was there. */
    public suspend fun refresh(): CallResult<Unit>

    /** The week's shows by channel (DISC-003). [region]: the country to say where they stream in, never kept. */
    public suspend fun onAir(region: String?): CallResult<DiscoverOnAir>

    /** A page of a season's titles, from 1 (DISC-002). */
    public suspend fun season(kind: SeasonKind, season: SeasonOfYear, page: Int): CallResult<SeasonPage>
}

internal class DiscoverRepository @Inject constructor(private val feed: HomeFeed, private val api: DefaultApi) :
    Discover {
    override val rows: Flow<List<DiscoverRow>?> = feed.parts.map { it.discover }.distinctUntilChanged()

    override suspend fun refresh(): CallResult<Unit> = feed.writer().askDiscover()

    override suspend fun onAir(region: String?): CallResult<DiscoverOnAir> =
        call({ api.getDiscoverOnAir(region) }) { it.body() }

    override suspend fun season(kind: SeasonKind, season: SeasonOfYear, page: Int): CallResult<SeasonPage> =
        call({ api.getDiscoverSeason(kind.sent, season.season.sent, season.year, page) }) { it.body() }
}

private val SeasonKind.sent: KindGetDiscoverSeason
    get() = when (this) {
        SeasonKind.Anime -> KindGetDiscoverSeason.anime
        SeasonKind.NewShows -> KindGetDiscoverSeason.showsNew
        SeasonKind.Returning -> KindGetDiscoverSeason.showsReturning
        SeasonKind.Films -> KindGetDiscoverSeason.movies
    }

private val Season.sent: SeasonGetDiscoverSeason
    get() = when (this) {
        Season.Winter -> SeasonGetDiscoverSeason.winter
        Season.Spring -> SeasonGetDiscoverSeason.spring
        Season.Summer -> SeasonGetDiscoverSeason.summer
        Season.Fall -> SeasonGetDiscoverSeason.fall
    }
