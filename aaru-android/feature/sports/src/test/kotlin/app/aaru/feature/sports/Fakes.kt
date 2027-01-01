package app.aaru.feature.sports

import app.aaru.api.generated.models.SportEntity
import app.aaru.api.generated.models.SportEntityKind
import app.aaru.api.generated.models.SportEntityList
import app.aaru.api.generated.models.SportEntityPage
import app.aaru.api.generated.models.SportEventDetail
import app.aaru.api.generated.models.SportFavorites
import app.aaru.api.generated.models.SportSchedule
import app.aaru.api.generated.models.SportSettings
import app.aaru.api.generated.models.SportStandings
import app.aaru.api.generated.models.SportStandingsList
import app.aaru.data.CallResult
import app.aaru.data.sports.MarksMade
import app.aaru.data.sports.SportMarks
import app.aaru.data.sports.Sports
import app.aaru.data.sports.SportsHere
import app.aaru.rules.SportRef
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** A server whose answers a test sets. [asked] is what was read, in order. */
internal class FakeSports : Sports {
    val asked = mutableListOf<String>()
    var follows: CallResult<SportFavorites> = CallResult.Done(following)
    var day: CallResult<SportSchedule> = CallResult.Done(schedule())
    var tables: CallResult<SportStandingsList> = CallResult.Done(app.aaru.feature.sports.tables)
    var table: CallResult<SportStandings> = CallResult.Done(app.aaru.feature.sports.table)
    var found: CallResult<SportEntityList> = CallResult.Done(SportEntityList(listOf(arsenal), unavailable = false))
    var event: CallResult<SportEventDetail> = CallResult.Done(derbyDetail)
    var page: CallResult<SportEntityPage> = CallResult.Done(arsenalPage)

    override suspend fun favorites() = follows.also { asked += "follows" }

    override suspend fun day(day: LocalDate, everything: Boolean) =
        this.day.also { asked += "$day ${if (everything) "all" else "favorites"}" }

    override suspend fun tables() = tables.also { asked += "tables" }

    override suspend fun table(league: String) = table.also { asked += "table $league" }

    override suspend fun picks(): CallResult<List<SportEntity>> =
        CallResult.Done(listOf(ufc, lakers)).also { asked += "picks" }

    override suspend fun find(name: String, kind: SportEntityKind?) = found.also { asked += "find $name $kind" }

    override suspend fun event(id: String) = event.also { asked += "event $id" }

    override suspend fun page(of: SportRef) = page.also { asked += "page ${of.id}" }
}

internal class FakeMarks : SportMarks {
    var answer: CallResult<Unit> = CallResult.Done(Unit)
    override val made = MutableStateFlow(MarksMade())

    override suspend fun follow(whom: SportRef, follow: Boolean) = answer.also {
        if (it is CallResult.Done) {
            made.update { made -> made.copy(follows = made.follows + (whom to follow), saved = made.saved + 1) }
        }
    }

    override suspend fun star(event: String, star: Boolean) = answer.also {
        if (it is CallResult.Done) {
            made.update { made -> made.copy(stars = made.stars + (event to star), saved = made.saved + 1) }
        }
    }
}

internal class FakeHere : SportsHere {
    /** Holds a write until it is completed. */
    var gate: CompletableDeferred<Unit>? = null
    var answer: CallResult<Unit> = CallResult.Done(Unit)
    override val setting = MutableStateFlow<SportSettings?>(SportSettings(available = true))

    override suspend fun look() = answer

    override suspend fun watchIn(country: String?): CallResult<Unit> {
        gate?.await()
        if (answer is CallResult.Done) setting.value = SportSettings(available = true, watchCountryCode = country)
        return answer
    }
}
