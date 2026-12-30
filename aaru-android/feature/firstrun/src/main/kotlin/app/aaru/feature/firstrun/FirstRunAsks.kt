package app.aaru.feature.firstrun

import app.aaru.data.CallResult
import app.aaru.data.firstrun.FirstPicks
import app.aaru.data.library.Library
import app.aaru.rules.Onboarding.Kind
import app.aaru.rules.kind
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Fetches what the screens show, into [held]. */
internal class FirstRunAsks(
    private val held: MutableStateFlow<FirstRunState>,
    private val from: FirstPicks,
    private val scope: CoroutineScope
) {
    private var relating: Job? = null
    private var relatedTo = emptyList<UUID>()

    /** Once for each kind, and again after it failed. */
    fun rows(kind: Kind) {
        val now = held.value.rows[kind]
        if (now is Rows.Loaded || now == Rows.Loading) return
        held.update { it.copy(rows = it.rows + (kind to Rows.Loading)) }
        scope.launch {
            val rows = when (val answer = from.rows(kind.media)) {
                is CallResult.Done -> Rows.Loaded(answer.value)
                is CallResult.Failure -> Rows.Failed(answer)
            }
            held.update { it.copy(rows = it.rows + (kind to rows)) }
        }
    }

    /**
     * What the saved picks are related to, unless nothing was saved since the last time. It is asked for early,
     * so it is mostly there when its turn comes.
     */
    fun related() {
        val titles = held.value.picks.mapNotNull { it.saved }.distinct().take(MOST_RELATED)
        if (titles.isEmpty() || titles == relatedTo) return
        relatedTo = titles
        relating?.cancel()
        relating = scope.launch {
            // Without an answer the flow goes on as if there were none.
            val answer = (from.related(titles) as? CallResult.Done)?.value.orEmpty()
            held.update { now ->
                now.copy(
                    related = answer.filter { (hit) -> hit.kind != null && !now.has(hit) && now.pick(hit) == null }
                )
            }
        }
    }

    suspend fun awaitRelated() {
        relating?.join()
    }

    /** What the imports brought. What was approved anywhere by now is in the [library]. */
    suspend fun brought(library: Library, computation: CoroutineDispatcher) {
        library.sync()
        val brought = withContext(computation) { brought(library.shelf.value.entries) }
        held.update { it.copy(brought = brought) }
    }

    private companion object {
        /** The most titles one question takes. */
        const val MOST_RELATED = 30
    }
}
