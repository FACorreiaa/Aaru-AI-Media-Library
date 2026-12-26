package app.aaru.feature.imports

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.TraktConnection
import app.aaru.data.CallResult
import app.aaru.data.imports.ImportFiles
import app.aaru.data.imports.ImportStart
import app.aaru.data.imports.Imports
import app.aaru.data.imports.ImportsIndex
import app.aaru.data.imports.PickedFile
import app.aaru.data.imports.TraktAccount
import app.aaru.rules.ImportSource
import app.aaru.rules.isUnderWay
import app.aaru.shelf.NameSaving
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What is on its way to the server. One at a time: the other doors wait. */
internal sealed interface Doing {
    data class Starting(val source: ImportSource) : Doing
}

/** What can be done with the user's Trakt account. */
internal enum class TraktStep : Doing { Connect, Import, Disconnect }

/** The username [source] is read by, being asked for. */
internal data class Asking(val source: ImportSource, val saving: NameSaving = NameSaving())

internal data class ImportsState(
    val index: ImportsIndex = ImportsIndex(),
    val trakt: TraktConnection? = null,
    val doing: Doing? = null,
    val asking: Asking? = null
) {
    val underWay: List<ImportJob> = index.jobs.orEmpty().filter { it.isUnderWay }
    val done: List<ImportJob> = index.jobs.orEmpty().filterNot { it.isUnderWay }
}

@HiltViewModel
internal class ImportsViewModel @Inject constructor(
    private val imports: Imports,
    private val files: ImportFiles,
    private val trakt: TraktAccount,
    private val saved: SavedStateHandle
) : ViewModel() {
    private val doing = MutableStateFlow<Doing?>(null)
    private val asking = MutableStateFlow<Asking?>(null)
    private val outcomes = Channel<Begun>(Channel.BUFFERED)

    val state: StateFlow<ImportsState> =
        combine(imports.index, trakt.connection, doing, asking, ::ImportsState)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STAYS_MILLIS), ImportsState())

    val begun: Flow<Begun> =
        merge(outcomes.receiveAsFlow(), trakt.failures.map { Begun.Not(NotBegun.TraktFailed) })

    /** For as long as the page is in view. */
    suspend fun watch(): Unit = coroutineScope {
        launch { trakt.refresh() }
        launch { imports.watch() }
    }

    fun refresh() {
        viewModelScope.launch { imports.refresh() }
    }

    /** The file picker may outlive the app, so what it was opened for is kept. */
    fun picking(source: ImportSource) {
        saved[PICKING] = source.name
    }

    fun picked(file: Uri?) {
        val source = saved.remove<String>(PICKING)?.let(ImportSource::valueOf)
        if (file == null || source == null) return
        one(Doing.Starting(source)) {
            val read = files.read(file, source.mostBytes)
            if (read is PickedFile.Read) {
                imports.start(ImportStart.Export(source, read.file)).begun()
            } else {
                Begun.Not(checkNotNull(read.problem(source)))
            }
        }
    }

    /** Asks for the username, or with null stops asking. */
    fun ask(source: ImportSource?) {
        asking.value = source?.let { Asking(it) }
    }

    /** The dialog stays, with what was typed, until the import is under way. */
    fun account(username: String) {
        val asked = asking.value?.copy(saving = NameSaving(saving = true)) ?: return
        asking.value = asked
        viewModelScope.launch {
            val answer = imports.start(ImportStart.Account(asked.source, username))
            val closed = asking.value !== asked
            when {
                closed -> Unit

                answer is CallResult.Failure -> asking.value = asked.copy(saving = NameSaving(problem = answer))

                else -> {
                    asking.value = null
                    outcomes.send(answer.begun())
                }
            }
        }
    }

    fun trakt(step: TraktStep) = one(step) {
        when (step) {
            TraktStep.Connect -> trakt.page().then(Begun::Page)
            TraktStep.Import -> imports.start(ImportStart.Trakt).begun()
            TraktStep.Disconnect -> (trakt.disconnect() as? CallResult.Failure)?.let { Begun.Not(NotBegun.Failed(it)) }
        }
    }

    fun noApp() {
        outcomes.trySend(Begun.Not(NotBegun.NoApp))
    }

    private fun one(what: Doing, work: suspend () -> Begun?) {
        if (!doing.compareAndSet(null, what)) return
        viewModelScope.launch {
            val outcome = work()
            doing.update { null }
            if (outcome != null) outcomes.send(outcome)
        }
    }

    private companion object {
        const val PICKING = "picking"
    }
}

internal fun CallResult<ImportJob>.begun(): Begun = then { Begun.Import(it.id) }

private fun <T> CallResult<T>.then(done: (T) -> Begun): Begun = when (this) {
    is CallResult.Done -> done(value)
    is CallResult.Failure -> Begun.Not(NotBegun.Failed(this))
}

/** How long a screen's state is kept up after it goes: turning the phone does not start it over. */
internal const val STAYS_MILLIS = 5_000L
