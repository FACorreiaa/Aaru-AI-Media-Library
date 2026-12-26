package app.aaru.feature.imports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.ImportDetail
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.ImportRow
import app.aaru.api.generated.models.ImportRow.Outcome
import app.aaru.data.CallResult
import app.aaru.data.imports.ImportPlans
import app.aaru.data.imports.Imports
import app.aaru.data.library.Library
import app.aaru.rules.canTick
import app.aaru.rules.isAllLeftOut
import app.aaru.rules.isWorking
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How many of the rows Aaru guesses at it got through. */
internal data class Guessing(val done: Int, val all: Int)

/**
 * One import.
 *
 * @property detail null until it came, with the ticks the server does not have yet already on it.
 * @property deciding the plan is being approved, discarded or undone.
 */
internal data class ImportState(
    val detail: ImportDetail? = null,
    val problem: CallResult.Failure? = null,
    val deciding: Boolean = false,
    val guessing: Guessing? = null
) {
    val sections: List<RowSection> = detail?.sections().orEmpty()
    val canApprove: Boolean get() = !deciding && guessing == null && detail?.isAllLeftOut == false
}

/**
 * The rows with one [outcome], at most [MOST_ROWS] of them.
 *
 * @property kept how many there are, but for those the user left out.
 * @property guessable how many the server can still guess at.
 */
internal data class RowSection(
    val outcome: Outcome,
    val rows: List<ImportRow>,
    val all: Int,
    val kept: Int,
    val guessable: Int,
    val canTick: Boolean
)

internal const val MOST_ROWS = 200

/** What needs the user first. Rows that were there already are only counted. */
private fun ImportDetail.sections(): List<RowSection> =
    listOf(Outcome.unmatched, Outcome.create, Outcome.update).mapNotNull { outcome ->
        val rows = rows.filter { it.outcome == outcome }
        RowSection(
            outcome = outcome,
            rows = rows.take(MOST_ROWS),
            all = rows.size,
            kept = rows.count { it.leftOut != true },
            guessable = if (job.state == ImportJob.State.planned) rows.count { it.guessable == true } else 0,
            canTick = rows.any(job::canTick)
        ).takeIf { rows.isNotEmpty() }
    }

/** What the page is told once. */
internal sealed interface Decided {
    data class Approved(val job: ImportJob) : Decided

    data object Undone : Decided

    /** The import is no more, and neither is its page. */
    data object Gone : Decided

    data class Failed(val why: CallResult.Failure) : Decided

    /** Nothing new was guessed: the catalog does not answer. */
    data object CatalogSilent : Decided
}

@HiltViewModel(assistedFactory = ImportViewModel.Factory::class)
internal class ImportViewModel @AssistedInject constructor(
    @Assisted private val id: UUID,
    private val plans: ImportPlans,
    private val imports: Imports,
    private val library: Library
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(id: UUID): ImportViewModel
    }

    /** [ticks]: by row, whether it was just left out. The tap shows at once, and the server's word follows. */
    private data class Held(
        val problem: CallResult.Failure? = null,
        val deciding: Boolean = false,
        val guessing: Guessing? = null,
        val ticks: Map<Int, Boolean> = emptyMap()
    )

    private val held = MutableStateFlow(Held())
    private val outcomes = Channel<Decided>(Channel.BUFFERED)

    val decided: Flow<Decided> = outcomes.receiveAsFlow()

    val state: StateFlow<ImportState> = combine(plans.detail(id), held) { detail, held ->
        val rows = detail?.rows?.map { row -> held.ticks[row.index]?.let { row.copy(leftOut = it) } ?: row }
        ImportState(rows?.let { detail.copy(rows = it) }, held.problem, held.deciding, held.guessing)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STAYS_MILLIS), ImportState())

    /** Reads it, and again once the server is done with it. */
    suspend fun watch() {
        while (load()?.job?.isWorking == true) imports.settled(id)
    }

    private suspend fun load(): ImportDetail? {
        held.update { it.copy(problem = null) }
        return when (val answer = plans.read(id)) {
            is CallResult.Done -> answer.value

            is CallResult.Failure -> {
                held.update { it.copy(problem = answer) }
                null
            }
        }
    }

    fun approve() = decide { plans.approve(id).said(Decided::Approved) }

    fun discard() = decide { plans.discard(id).said { Decided.Gone } }

    fun undoListens() = decide { plans.undoListens(id).said { Decided.Gone } }

    /** Takes the whole import back, from the toast that said it is in. */
    fun undo(action: UUID) = decide { library.undo(action).said { Decided.Undone } }

    private fun decide(send: suspend () -> Decided) {
        if (held.value.deciding) return
        held.update { it.copy(deciding = true) }
        viewModelScope.launch {
            val came = send()
            held.update { it.copy(deciding = false) }
            outcomes.send(came)
        }
    }

    /** Every tap counts, in the order they were made. */
    fun leaveOut(row: ImportRow, leftOut: Boolean) {
        held.update { it.copy(ticks = it.ticks + (row.index to leftOut)) }
        viewModelScope.launch {
            val answer = plans.leaveOut(id, row.index, leftOut)
            // A later tap on the same row is still on its way.
            held.update { if (it.ticks[row.index] == leftOut) it.copy(ticks = it.ticks - row.index) else it }
            if (answer is CallResult.Failure) outcomes.send(Decided.Failed(answer))
        }
    }

    /** One call guesses at what fits in a few seconds, so this asks again for as long as fewer are left. */
    fun guess() {
        if (held.value.guessing != null) return
        held.update { it.copy(guessing = Guessing(0, 0)) }
        viewModelScope.launch {
            val problem = guessAll(plans.detail(id).first()?.rows.orEmpty().count { it.guessable == true })
            held.update { it.copy(guessing = null) }
            problem?.let { outcomes.send(it) }
        }
    }

    private suspend fun guessAll(all: Int): Decided? {
        var left = all
        var problem: Decided? = null
        while (left > 0 && problem == null) {
            held.update { it.copy(guessing = Guessing(all - left, all)) }
            val answer = plans.guess(id)
            problem = when {
                answer is CallResult.Failure -> Decided.Failed(answer)
                answer is CallResult.Done && answer.value >= left -> Decided.CatalogSilent
                else -> null
            }
            if (answer is CallResult.Done) left = answer.value
        }
        return problem
    }
}

private fun <T> CallResult<T>.said(done: (T) -> Decided): Decided = when (this) {
    is CallResult.Done -> done(value)
    is CallResult.Failure -> Decided.Failed(this)
}
