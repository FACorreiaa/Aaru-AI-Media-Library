package app.aaru.feature.sports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.api.generated.models.SportEvent
import app.aaru.design.AaruSpace
import app.aaru.design.SectionTitle
import app.aaru.rules.SportRef

/** One league, team or player. [name] is what it is called until its page is there. */
@Composable
public fun SportEntityRoute(whom: SportRef, name: String, places: SportsPlaces, modifier: Modifier = Modifier) {
    val model = hiltViewModel<EntityViewModel, EntityViewModel.Factory> { it.create(whom) }
    val state by model.state.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    Following(model) { model.follow() }
    val taps = rememberTaps(model.marking, toasts)
    val on = remember(model, places, taps) { EntityCallbacks(places, taps, model::refresh) }
    EntityScreen(name, state, toasts, on, modifier)
}

@Composable
internal fun EntityScreen(
    name: String,
    state: EntityState,
    toasts: SnackbarHostState,
    on: EntityCallbacks,
    modifier: Modifier = Modifier
) = SportsPage(state.page.value?.entity?.name ?: name, toasts, on.to.onBack, modifier) {
    Answered(state.page, stringResource(R.string.sports_entity_not_loaded, name), on.onRefresh) { page ->
        LazyColumn(Modifier.fillMaxSize()) {
            behind(state.page.problem)
            item("name") {
                Column(Modifier.padding(AaruSpace.large), Arrangement.spacedBy(AaruSpace.medium)) {
                    EntityName(page.entity)
                    FollowChip(page.entity, state.marks, on.taps)
                }
            }
            events("live", R.string.sports_live, page.live, state, on)
            events("next", R.string.sports_next, page.next, state, on)
            events("results", R.string.sports_results, page.previous, state, on)
            val none = page.live.isEmpty() && page.next.isEmpty() && page.previous.isEmpty()
            if (page.pending || none) {
                item("quiet") {
                    val says = when {
                        page.pending -> R.string.sports_fetching
                        page.unavailable -> R.string.sports_silent
                        else -> R.string.sports_no_fixtures
                    }
                    QuietLine(stringResource(says), Modifier.padding(AaruSpace.large), working = page.pending)
                }
            }
            credit()
        }
    }
}

private fun LazyListScope.events(
    part: String,
    title: Int,
    events: List<SportEvent>,
    state: EntityState,
    on: EntityCallbacks
) {
    if (events.isEmpty()) return
    item(part) { SectionTitle(stringResource(title), Modifier.padding(AaruSpace.large)) }
    items(events, key = { "$part-${it.id}" }, contentType = { "event" }) { event ->
        EventRow(
            event,
            RowLook(state.now, showsDay = true),
            state.marks.stars(event),
            { on.to.onEvent(event.id) },
            Modifier.padding(horizontal = AaruSpace.xsmall)
        )
    }
}
