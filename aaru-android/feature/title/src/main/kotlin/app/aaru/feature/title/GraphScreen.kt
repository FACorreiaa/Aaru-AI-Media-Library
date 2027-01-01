package app.aaru.feature.title

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.RelationGraph
import app.aaru.api.generated.models.RelationOrder
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.LoadFailed
import app.aaru.design.Muted
import app.aaru.design.OutlineButton
import app.aaru.design.OwlMessage
import app.aaru.design.R as Design
import app.aaru.design.Segments
import app.aaru.design.ToastHost
import app.aaru.rules.centre
import app.aaru.rules.hasChain
import app.aaru.shelf.Behind

/** A title's whole relation graph, or a list in its order. */
@Composable
internal fun GraphScreen(
    state: GraphState,
    planning: Boolean,
    toasts: SnackbarHostState,
    on: GraphCallbacks,
    modifier: Modifier = Modifier
) {
    val isList = state.asked.of is GraphOf.List
    val graph = state.graph
    Scaffold(
        modifier,
        topBar = {
            GraphBar(if (isList) stringResource(R.string.graph_list) else graph?.centre?.ref?.title, on.onBack)
        },
        snackbarHost = { ToastHost(toasts) },
        contentWindowInsets = WindowInsets()
    ) { inside ->
        Box(
            Modifier
                .padding(inside)
                .fillMaxSize()
        ) {
            when {
                graph != null && graph.nodes.size >= (if (isList) 1 else 2) -> Drawn(
                    state,
                    graph,
                    planning,
                    on
                )

                graph != null -> Alone {
                    OwlMessage(stringResource(R.string.graph_none), stringResource(R.string.graph_none_body))
                }

                state.problem != null && !state.loading -> Alone {
                    LoadFailed(stringResource(R.string.graph_failed), words(state.problem), on.onRetry)
                }

                else -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
        }
    }
}

@Composable
private fun Alone(content: @Composable () -> Unit) = Box(
    Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
) { content() }

@Composable
private fun Drawn(state: GraphState, graph: RelationGraph, planning: Boolean, on: GraphCallbacks) {
    val isTitle = state.asked.of is GraphOf.Title
    Column(Modifier.fillMaxSize()) {
        if (graph.storyOrderAvailable) {
            Segments(
                listOf(
                    RelationOrder.release to stringResource(R.string.graph_release),
                    RelationOrder.story to stringResource(R.string.graph_story)
                ),
                state.asked.order,
                on.onOrder,
                stringResource(R.string.graph_order)
            )
        }
        val line = Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.xsmall)
        state.problem?.let { Behind(it, line) }
        if (graph.partial) Muted(stringResource(R.string.graph_partial), line)
        // It keeps its place, or the graph would move with every read.
        Box(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        GraphCanvas(graph, on.onOpen, Modifier.weight(1f), on.onCentre.takeIf { isTitle })
        if (isTitle) Foot(graph, planning, on.onPlan)
    }
}

/** The chain as something to add, and where the relations are from. */
@Composable
private fun Foot(graph: RelationGraph, planning: Boolean, onPlan: () -> Unit) = Column(
    Modifier
        .fillMaxWidth()
        .padding(horizontal = AaruSpace.large, vertical = AaruSpace.small),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
) {
    if (graph.hasChain) {
        OutlineButton(stringResource(R.string.graph_add), onPlan, Modifier.widthIn(max = 420.dp), working = planning)
    }
    Muted(stringResource(R.string.graph_credit), small = true)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GraphBar(title: String?, onBack: () -> Unit) = TopAppBar(
    title = {
        Text(
            title ?: stringResource(R.string.related),
            Modifier.semantics { heading() },
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    },
    navigationIcon = {
        IconButton(onBack) { Icon(painterResource(Design.drawable.ic_back), stringResource(Design.string.back)) }
    },
    windowInsets = WindowInsets.statusBars,
    colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = AaruTheme.colors.paper)
)
