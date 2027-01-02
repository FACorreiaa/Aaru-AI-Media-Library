package app.aaru.navigation

import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import app.aaru.feature.sports.SportEntityRoute
import app.aaru.feature.sports.SportEventRoute
import app.aaru.feature.sports.SportsFindRoute
import app.aaru.feature.sports.SportsPlaces
import app.aaru.feature.sports.SportsRoute
import app.aaru.rules.SportRef

/** Sports and its pages. A match leads to its teams, and a team to its matches, one over the other. */
internal fun EntryProviderScope<NavKey>.sports(stack: NavBackStack<NavKey>, inside: Modifier = Modifier) {
    val places = SportsPlaces(
        onBack = { stack.close() },
        onEvent = { stack.open(SportEventPage(it)) },
        onEntity = { whom, name -> stack.open(SportEntityPage(whom.kind, whom.id, name)) },
        onFind = { stack.open(SportsFindPage) }
    )
    entry<SportsHome> { SportsRoute(places, inside) }
    entry<SportEventPage> { (id) -> SportEventRoute(id, places, inside) }
    entry<SportEntityPage> { (kind, id, name) ->
        SportEntityRoute(remember(kind, id) { SportRef(kind, id) }, name, places, inside)
    }
    entry<SportsFindPage> { SportsFindRoute(places, inside) }
}
