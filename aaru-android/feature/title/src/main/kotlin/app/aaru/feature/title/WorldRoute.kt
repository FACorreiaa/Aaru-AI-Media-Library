package app.aaru.feature.title

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.api.generated.models.World
import app.aaru.data.CallResult
import app.aaru.design.Toast
import app.aaru.design.ToastTone
import app.aaru.design.show
import app.aaru.rules.hit
import java.util.UUID
import kotlinx.coroutines.flow.collectLatest

/** The World that the title [title] is part of. */
@Composable
public fun WorldRoute(title: UUID, places: TitlePlaces, modifier: Modifier = Modifier) {
    val model = hiltViewModel<WorldViewModel, WorldViewModel.Factory> { it.create(title) }
    val state by model.state.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    val words = LocalResources.current
    val leads by rememberUpdatedState(places)
    val onShare = rememberSharesPath(toasts)
    LifecycleEventEffect(Lifecycle.Event.ON_START) { model.refresh() }
    LaunchedEffect(model, toasts, words) {
        model.planned.collectLatest { plan ->
            when (plan) {
                is CallResult.Done -> leads.onImport(plan.value)

                is CallResult.Failure ->
                    toasts.show(problem(words, plan, words.getString(R.string.world_not_planned)))
            }
        }
    }
    WorldScreen(
        page = state,
        toasts = toasts,
        on = remember(model, places, onShare) {
            WorldCallbacks(
                onBack = places.onBack,
                onRetry = model::refresh,
                onOpen = { node, lane -> node.libraryItemId?.let(places.onOpen) ?: places.onHit(node.hit(lane)) },
                onShare = onShare,
                onPlan = model::planRest
            )
        },
        modifier = modifier
    )
}

/** Draws the user's path through a World and hands the picture to the system's sheet. Nothing is uploaded. */
@Composable
private fun rememberSharesPath(toasts: SnackbarHostState): (World) -> Unit {
    val model = hiltViewModel<SharedPictureViewModel>()
    val context = LocalContext.current
    val words = LocalResources.current
    val draw = rememberWorldCard()
    LaunchedEffect(model, toasts, words) {
        model.ready.collectLatest { uri ->
            if (uri == null) {
                toasts.show(Toast(words.getString(R.string.world_not_shared), ToastTone.Problem))
            } else {
                context.startActivity(shareSheet(uri, words.getString(R.string.world_share)))
            }
        }
    }
    return remember(model, draw) { { world -> model.share(draw(world)) } }
}
