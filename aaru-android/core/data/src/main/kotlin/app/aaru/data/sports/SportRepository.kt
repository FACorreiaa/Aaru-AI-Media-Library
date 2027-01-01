package app.aaru.data.sports

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.SportEntity
import app.aaru.api.generated.models.SportEntityKind
import app.aaru.api.generated.models.SportEntityList
import app.aaru.api.generated.models.SportEntityPage
import app.aaru.api.generated.models.SportEvent
import app.aaru.api.generated.models.SportEventDetail
import app.aaru.api.generated.models.SportFavorites
import app.aaru.api.generated.models.SportSchedule
import app.aaru.api.generated.models.SportScheduleScope
import app.aaru.api.generated.models.SportStandings
import app.aaru.api.generated.models.SportStandingsList
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.rules.SportRef
import app.aaru.rules.ref
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

internal class SportRepository @Inject constructor(
    private val api: DefaultApi,
    private val marks: SportMarkKeeper,
    private val clock: Clock
) : Sports {
    override suspend fun favorites(): CallResult<SportFavorites> = marks.settling(
        { call({ api.getSportFavorites() }) { it.body() } }
    ) { all ->
        val followed = all.items.map { it.entity.ref }.toSet()
        copy(follows = follows.mapValues { (whom, _) -> whom in followed })
    }

    override suspend fun day(day: LocalDate, everything: Boolean): CallResult<SportSchedule> = marks.settling(
        {
            val scope = if (everything) SportScheduleScope.all else SportScheduleScope.favorites
            call({ api.getSportSchedule(day.toString(), clock.zone.id, scope) }) { it.body() }
        }
    ) { shown -> settled(shown.groups.flatMap { it.events }) }

    override suspend fun tables(): CallResult<SportStandingsList> = call({ api.getSportStandingsList() }) { it.body() }

    override suspend fun table(league: String): CallResult<SportStandings> =
        call({ api.getSportStandings(league) }) { it.body() }

    override suspend fun picks(): CallResult<List<SportEntity>> =
        call({ api.getSportSuggestions() }) { it.body()?.items }

    override suspend fun find(name: String, kind: SportEntityKind?): CallResult<SportEntityList> = marks.settling({
        // The provider may name one twice, and a list shows each once.
        call({
            api.searchSports(name, kind)
        }) { it.body()?.run { copy(items = items.distinctBy { one -> one.ref }) } }
    }) { settledFollows(it.items) }

    override suspend fun event(id: String): CallResult<SportEventDetail> =
        marks.settling({ call({ api.getSportEvent(id) }) { it.body() } }) { settled(listOf(it.event)) }

    override suspend fun page(of: SportRef): CallResult<SportEntityPage> =
        marks.settling({ call({ api.getSportEntity(of.kind, of.id) }) { it.body() } }) {
            settledFollows(listOf(it.entity))
        }
}

/**
 * The server has said of these itself. What it said stays over what was changed here, and is not only dropped:
 * a list read before the change may still be on a page under this one.
 */
private fun MarksMade.settled(events: List<SportEvent>): MarksMade {
    val said = events.associate { it.id to (it.isPinned == true) }
    return copy(stars = stars.mapValues { (event, star) -> said[event] ?: star })
}

private fun MarksMade.settledFollows(entities: List<SportEntity>): MarksMade {
    val said = entities.associate { it.ref to it.following }
    return copy(follows = follows.mapValues { (whom, follow) -> said[whom] ?: follow })
}
