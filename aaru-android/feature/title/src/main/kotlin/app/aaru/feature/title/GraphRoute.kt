package app.aaru.feature.title

import android.content.res.Resources
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.data.CallResult
import app.aaru.design.R as Design
import app.aaru.design.Toast
import app.aaru.design.ToastTone
import app.aaru.design.show
import kotlinx.coroutines.flow.collectLatest

/** The graph [of] a title, or of a list. */
@Composable
public fun GraphRoute(of: GraphOf, places: TitlePlaces, modifier: Modifier = Modifier) {
    val model = hiltViewModel<GraphViewModel, GraphViewModel.Factory> { it.create(of) }
    val state by model.state.collectAsStateWithLifecycle()
    val planning by model.planning.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    val words = LocalResources.current
    val leads by rememberUpdatedState(places)
    LifecycleEventEffect(Lifecycle.Event.ON_START) { model.refresh() }
    LaunchedEffect(model, toasts, words) {
        model.news.collectLatest { news ->
            when (news) {
                is GraphNews.Planned -> leads.onImport(news.id)

                is GraphNews.NotPlanned ->
                    toasts.show(problem(words, news.why, words.getString(R.string.graph_not_planned)))

                is GraphNews.NotCentred ->
                    toasts.show(problem(words, news.why, words.getString(R.string.graph_not_centred, news.title)))
            }
        }
    }
    GraphScreen(
        state = state,
        planning = planning,
        toasts = toasts,
        on = remember(model, places) {
            GraphCallbacks(
                onBack = places.onBack,
                onRetry = model::refresh,
                onOpen = places::open,
                onOrder = model::order,
                onCentre = model::centre,
                onPlan = model::planChain
            )
        },
        modifier = modifier
    )
}

/** The server's own words when it gave any. */
internal fun problem(words: Resources, why: CallResult.Failure, otherwise: String) = Toast(
    when (why) {
        CallResult.Offline -> words.getString(Design.string.offline)
        is CallResult.Refused -> why.message ?: otherwise
    },
    ToastTone.Problem
)
