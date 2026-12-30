package app.aaru.feature.firstrun

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.AISharing
import app.aaru.data.CallResult
import app.aaru.data.di.DefaultDispatcher
import app.aaru.data.firstrun.AiSharing
import app.aaru.data.firstrun.FirstPicks
import app.aaru.data.firstrun.FirstRun
import app.aaru.data.library.Library
import app.aaru.rules.LibraryIndex
import app.aaru.rules.Onboarding.Kind
import app.aaru.rules.Onboarding.Step
import app.aaru.rules.kind
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A new account's first run (ONB-001; iOS: `OnboardingModel` with `OnboardingFlow`). */
@HiltViewModel
internal class FirstRunViewModel @Inject constructor(
    private val firstRun: FirstRun,
    private val sharing: AiSharing,
    private val from: FirstPicks,
    library: Library,
    @DefaultDispatcher computation: CoroutineDispatcher
) : ViewModel() {
    private val held = MutableStateFlow(
        FirstRunState(asksSharing = sharing.standing.value.sharing == AISharing.State.unanswered)
    )
    val state: StateFlow<FirstRunState> = held.asStateFlow()
    private val saves = FirstRunSaves(held, from)

    /** What the saved picks are related to is asked for early, so it is mostly there when its turn comes. */
    private var relating: Job? = null
    private var relatedTo = emptyList<UUID>()

    init {
        viewModelScope.launch {
            library.shelf
                .map { it.entries }
                .distinctUntilChanged { old, new -> old === new }
                .map(::LibraryIndex)
                .flowOn(computation)
                .collect { index -> held.update { it.copy(library = index) } }
        }
    }

    /** What the user chose on a screen. */
    fun change(choice: (FirstRunState) -> FirstRunState) = held.update(choice)

    fun loadRows(kind: Kind) {
        val now = held.value.rows[kind]
        if (now is Rows.Loaded || now == Rows.Loading) return
        held.update { it.copy(rows = it.rows + (kind to Rows.Loading)) }
        viewModelScope.launch {
            val rows = when (val answer = from.rows(kind.media)) {
                is CallResult.Done -> Rows.Loaded(answer.value)
                is CallResult.Failure -> Rows.Failed(answer)
            }
            held.update { it.copy(rows = it.rows + (kind to rows)) }
        }
    }

    /** Saves what the screen holds, then goes on. What could not be saved stays, and so does the screen. */
    fun next() = working {
        val saved = when (val screen = held.value.screen) {
            is Screen.Of -> when (val step = screen.step) {
                is Step.Pick -> saves.picks(step.kind).also { relate() }
                Step.Related -> saves.related()
                Step.Favorites -> saves.stars()
                Step.Kinds, Step.History, Step.Notifications -> true
            }

            Screen.AiSharing -> true
        }
        if (saved) goOn()
    }

    fun answer(allowed: Boolean) = working {
        held.update { it.copy(answering = allowed) }
        val answer = sharing.answer(allowed)
        held.update { it.copy(answering = null) }
        when (answer) {
            is CallResult.Done -> goOn()
            is CallResult.Failure -> held.update { it.copy(problem = Problem.AnswerNotSaved(answer)) }
        }
    }

    fun back() {
        val now = held.value
        val previous = now.previous
        if (!now.busy && previous != null) go(previous, forward = false)
    }

    /** Ends the whole flow. What was saved stays. */
    fun skip() {
        if (!held.value.busy) firstRun.finish(skipped = true)
    }

    /** One thing at a time. */
    private fun working(work: suspend () -> Unit) {
        if (held.value.busy) return
        held.update { it.copy(busy = true, problem = null) }
        viewModelScope.launch {
            try {
                work()
            } finally {
                held.update { it.copy(busy = false) }
            }
        }
    }

    private suspend fun goOn() {
        // Whether there are related titles decides what comes after the pickers and favorites.
        if (held.value.next.waitsForRelated) relating?.join()
        val next = held.value.next
        if (next == null) firstRun.finish(skipped = false) else go(next, forward = true)
    }

    private fun go(to: Screen, forward: Boolean) {
        held.update { it.copy(screen = to, forward = forward, problem = null) }
        ((to as? Screen.Of)?.step as? Step.Pick)?.let { loadRows(it.kind) }
    }

    /** Asks what the saved picks are related to, unless nothing was saved since the last time. */
    private fun relate() {
        val titles = held.value.picks.mapNotNull { it.saved }.distinct().take(MOST_RELATED)
        if (titles.isEmpty() || titles == relatedTo) return
        relatedTo = titles
        relating?.cancel()
        relating = viewModelScope.launch {
            // Without an answer the flow goes on as if there were none.
            val answer = (from.related(titles) as? CallResult.Done)?.value.orEmpty()
            held.update { now ->
                now.copy(
                    related = answer.filter {
                        it.hit.kind != null && !now.has(it.hit) && now.pick(it.hit) == null
                    }
                )
            }
        }
    }

    private companion object {
        /** The most titles one question about related ones takes. */
        const val MOST_RELATED = 30
    }
}

private val Screen?.waitsForRelated: Boolean
    get() = this !is Screen.Of || step == Step.Related || step == Step.Notifications
