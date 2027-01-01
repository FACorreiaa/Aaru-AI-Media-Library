package app.aaru.data.sports

import app.aaru.api.generated.models.SportEntity
import app.aaru.api.generated.models.SportEntityKind
import app.aaru.api.generated.models.SportEntityList
import app.aaru.api.generated.models.SportEntityPage
import app.aaru.api.generated.models.SportEventDetail
import app.aaru.api.generated.models.SportFavorites
import app.aaru.api.generated.models.SportSchedule
import app.aaru.api.generated.models.SportStandings
import app.aaru.api.generated.models.SportStandingsList
import app.aaru.data.CallResult
import app.aaru.rules.SportRef
import java.time.LocalDate

/** Sports from the provider (SPT-002). Catalog data: never a title, and never in the library. */
public interface Sports {
    /** Each league, team and player the user follows, with what is live, next and last. */
    public suspend fun favorites(): CallResult<SportFavorites>

    /** What is on, on [day] where the user is: of [everything] in their leagues, or only what they follow or starred. */
    public suspend fun day(day: LocalDate, everything: Boolean): CallResult<SportSchedule>

    /** The tables of the leagues the user follows, and of their teams' leagues. */
    public suspend fun tables(): CallResult<SportStandingsList>

    /** One league's table. */
    public suspend fun table(league: String): CallResult<SportStandings>

    /** What to start with: the same for everyone. */
    public suspend fun picks(): CallResult<List<SportEntity>>

    /** Who and what is called [name]. A null [kind] looks for all three. */
    public suspend fun find(name: String, kind: SportEntityKind?): CallResult<SportEntityList>

    /** One match or card, and where to watch it. */
    public suspend fun event(id: String): CallResult<SportEventDetail>

    /** One league, team or player, with its fixtures and results. */
    public suspend fun page(of: SportRef): CallResult<SportEntityPage>
}
