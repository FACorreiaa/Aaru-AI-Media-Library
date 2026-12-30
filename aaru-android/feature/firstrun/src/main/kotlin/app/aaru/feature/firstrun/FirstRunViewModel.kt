package app.aaru.feature.firstrun

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.AISharing
import app.aaru.data.CallResult
import app.aaru.data.di.DefaultDispatcher
import app.aaru.data.firstrun.AiSharing
import app.aaru.data.firstrun.FirstPicks
import app.aaru.data.firstrun.FirstRun
import app.aaru.data.imports.Imports
import app.aaru.data.library.Library
import app.aaru.rules.LibraryIndex
import app.aaru.rules.Onboarding.Kind
import app.aaru.rules.Onboarding.Path
import app.aaru.rules.Onboarding.Step
import app.aaru.rules.kind
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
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
    from: FirstPicks,
    imports: Imports,
    private val library: Library,
    @DefaultDispatcher private val computation: CoroutineDispatcher
) : ViewModel() {
    private val held = MutableStateFlow(
        FirstRunState(asksSharing = sharing.standing.value.sharing == AISharing.State.unanswered)
    )
    val state: StateFlow<FirstRunState> = held.asStateFlow()
    private val saves = FirstRunSaves(held, from)
    private val asks = FirstRunAsks(held, from, viewModelScope)

    init {
        viewModelScope.launch { imports.refresh() }
        viewModelScope.launch {
            imports.index.collect { index -> held.update { it.copy(imports = index.jobs.orEmpty()) } }
        }
        viewModelScope.launch {
            library.shelf
                .map { it.entries }
                .distinctUntilChanged { old, new -> old === new }
                .map(::LibraryIndex)
                .flowOn(computation)
                .collect { index -> held.update { it.copy(library = index) } }
        }
    }

    /** Bringing a history in, from the import that was [started] before or from all the ways there are. */
    fun bring(started: StartedImport? = null) = working {
        val landed = started?.stands == StartedImport.Stands.Landed
        held.update { it.onto(Path.History).copy(opening = started?.job?.id?.takeUnless { landed }) }
        if (landed) asks.brought(library, computation)
        goOn(if (landed) Screen.Of(Step.History) else held.value.screen)
    }

    /** What the user chose on a screen. */
    fun change(choice: (FirstRunState) -> FirstRunState) = held.update(choice)

    fun loadRows(kind: Kind) = asks.rows(kind)

    /** Saves what the screen holds, then goes on. What could not be saved stays, and so does the screen. */
    fun next() = working {
        val saved = when (val screen = held.value.screen) {
            is Screen.Of -> when (val step = screen.step) {
                is Step.Pick -> saves.picks(step.kind).also { asks.related() }
                Step.Related -> saves.related()
                Step.Favorites -> saves.stars()
                Step.Kinds -> true.also { held.update { it.onto(Path.Picks) } }
                Step.History -> true.also { asks.brought(library, computation) }
                Step.Notifications -> true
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

    private suspend fun goOn(from: Screen = held.value.screen) {
        // Whether there are related titles decides what comes after the pickers and favorites.
        if (held.value.after(from).waitsForRelated) asks.awaitRelated()
        val next = held.value.after(from)
        if (next == null) firstRun.finish(skipped = false) else go(next, forward = true)
    }

    private fun go(to: Screen, forward: Boolean) {
        held.update { it.copy(screen = to, forward = forward, problem = null) }
        ((to as? Screen.Of)?.step as? Step.Pick)?.let { loadRows(it.kind) }
    }
}

private val Screen?.waitsForRelated: Boolean
    get() = this !is Screen.Of || step == Step.Related || step == Step.Notifications
