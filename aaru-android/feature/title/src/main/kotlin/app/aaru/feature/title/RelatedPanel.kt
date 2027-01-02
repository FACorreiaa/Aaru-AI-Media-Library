package app.aaru.feature.title

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.api.generated.models.RelationGraph
import app.aaru.api.generated.models.RelationNode
import app.aaru.design.AaruSpace
import app.aaru.design.AskedFrom
import app.aaru.design.LocalAskAaru
import app.aaru.design.Muted
import app.aaru.design.OutlineButton
import app.aaru.design.R as Design
import app.aaru.rules.RelatedGroup
import app.aaru.rules.RelatedTitles
import app.aaru.rules.centre
import app.aaru.rules.hit
import app.aaru.rules.related
import java.util.UUID

/** What a title's page says of its related titles. */
internal sealed interface Related {
    /** [name] is the title they are related to, by its [id] when it has one. */
    data class Titles(val groups: List<RelatedTitles>, val startsAt: String?, val name: String, val id: UUID? = null) :
        Related

    /** It did not load. [loading]: it is being asked for again. */
    data class Failed(val loading: Boolean) : Related
}

/** Null while there is nothing to say: still on its way for the first time, or related to nothing. */
internal fun GraphState.related(): Related? {
    val graph: RelationGraph? = graph
    return when {
        graph != null -> graph.related().takeIf { it.isNotEmpty() }?.let {
            val name = graph.centre?.ref?.title.orEmpty()
            Related.Titles(it, graph.startHere, name, (asked.of as? GraphOf.Title)?.id)
        }

        problem != null -> Related.Failed(loading)

        else -> null
    }
}

internal class RelatedCallbacks(
    val onOpen: (RelationNode) -> Unit = {},
    val onGraph: () -> Unit = {},
    val onRetry: () -> Unit = {}
)

/** The related titles of [title], read again each time the page is come back to, and what a tap does. */
@Composable
internal fun rememberRelated(title: UUID?, places: TitlePlaces): Pair<Related?, RelatedCallbacks> {
    if (title == null) return null to RelatedCallbacks()
    val model = hiltViewModel<RelatedViewModel, RelatedViewModel.Factory>(key = "related $title") { it.create(title) }
    val state by model.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { model.refresh() }
    return state.related() to RelatedCallbacks(places::open, { places.story.onGraph(title) }, model::refresh)
}

/** Its page in the library, or the catalog's. */
internal fun TitlePlaces.open(node: RelationNode) = node.libraryItemId?.let(onOpen) ?: onHit(node.hit)

/** The titles one relation away, by how they stand to this one (GRAPH-002). */
@Composable
internal fun RelatedPanel(related: Related, on: RelatedCallbacks, modifier: Modifier = Modifier) = Panel(modifier) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        PanelTitle(stringResource(R.string.related))
        if (related is Related.Titles) {
            FlowRow {
                AskForMore(related)
                TextButton(on.onGraph) {
                    Icon(painterResource(Design.drawable.ic_graph), contentDescription = null, Modifier.size(20.dp))
                    Text(stringResource(R.string.related_graph), Modifier.padding(start = AaruSpace.small))
                }
            }
        }
    }
    when (related) {
        is Related.Failed -> {
            Muted(stringResource(R.string.related_failed))
            OutlineButton(stringResource(Design.string.try_again), on.onRetry, working = related.loading)
        }

        is Related.Titles -> related.groups.forEach { (group, nodes) ->
            Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
                Muted(stringResource(group.label), Modifier.semantics { heading() })
                LazyRow(horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
                    items(nodes, key = { it.key }) { node ->
                        RelatedCard(node, startsHere = node.key == related.startsAt, onOpen = { on.onOpen(node) })
                    }
                }
            }
        }
    }
}

/**
 * The catalogs know sequels and adaptations, not every story set in one world. That is a question for Aaru, whose
 * answer is its own suggestion to review and never joins these.
 */
@Composable
private fun AskForMore(related: Related.Titles) {
    val ask = LocalAskAaru.current ?: return
    val question = stringResource(R.string.related_question, related.name)
    TextButton({ ask(AskedFrom("title", related.id, question = question)) }) {
        Text(stringResource(R.string.related_ask))
    }
}

private val RelatedGroup.label: Int
    get() = when (this) {
        RelatedGroup.Before -> R.string.related_before
        RelatedGroup.After -> R.string.related_after
        RelatedGroup.BasedOn -> R.string.related_based_on
        RelatedGroup.Adaptations -> R.string.related_adaptations
        RelatedGroup.MainStory -> R.string.related_main_story
        RelatedGroup.SideStories -> R.string.related_side_stories
        RelatedGroup.SpinOffs -> R.string.related_spin_offs
        RelatedGroup.Alternatives -> R.string.related_alternatives
        RelatedGroup.Summaries -> R.string.related_summaries
        RelatedGroup.Other -> R.string.related
    }
