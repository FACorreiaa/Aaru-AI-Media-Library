package app.aaru.feature.title

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.TitleDetail
import app.aaru.data.CallResult
import app.aaru.data.di.DefaultDispatcher
import app.aaru.data.library.Library
import app.aaru.data.title.TitlePages
import app.aaru.rules.LibraryIndex
import app.aaru.rules.MediaKind
import app.aaru.rules.kind
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * A title that is not in the library (LIB-006).
 *
 * @property hit what the search said of it, which is there from the start.
 * @property title the rest, null until it has loaded. [failed] is why it did not.
 * @property item the library's own item, once there is one: its page takes this one's place, and keeps it.
 * @property related the titles one relation away, null while there is nothing to say of them.
 */
internal data class CatalogPage(
    val hit: CatalogHit,
    val kind: MediaKind,
    val title: TitleDetail? = null,
    val failed: CallResult.Failure? = null,
    val adding: Boolean = false,
    val item: UUID? = null,
    val related: Related? = null
)

@HiltViewModel(assistedFactory = CatalogViewModel.Factory::class)
internal class CatalogViewModel @AssistedInject constructor(
    @Assisted private val hit: CatalogHit,
    private val pages: TitlePages,
    private val library: Library,
    @DefaultDispatcher computation: CoroutineDispatcher
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(hit: CatalogHit): CatalogViewModel
    }

    private val held = MutableStateFlow(CatalogPage(hit, checkNotNull(hit.kind) { "Search shows no other kind." }))
    private val refusals = Channel<CallResult.Failure>(Channel.BUFFERED)

    val page: StateFlow<CatalogPage> = held.asStateFlow()

    /** Why it was not added. */
    val refused: Flow<CallResult.Failure> = refusals.receiveAsFlow()

    init {
        // It can be added elsewhere, or be there once the shelf is back from the disk.
        val item = library.shelf.mapNotNull { LibraryIndex(it.entries).find(hit) }.flowOn(computation)
        viewModelScope.launch { found(item.first()) }
    }

    private fun found(item: UUID) = held.update { it.copy(item = it.item ?: item) }

    /** Asks for what is not here yet. */
    fun load() {
        if (held.value.title != null || held.value.item != null) return
        held.update { it.copy(failed = null) }
        viewModelScope.launch {
            when (val answer = pages.resolve(hit)) {
                is CallResult.Failure -> held.update { it.copy(failed = answer) }

                is CallResult.Done -> {
                    held.update { it.copy(title = answer.value.title, failed = null) }
                    answer.value.libraryItemId?.let(::found)
                }
            }
        }
    }

    /** A second tap while one is on its way adds nothing. */
    fun add(status: LibraryStatus) {
        if (held.value.adding) return
        held.update { it.copy(adding = true) }
        viewModelScope.launch {
            when (val answer = library.add(hit, status)) {
                is CallResult.Done -> found(answer.value.id)
                is CallResult.Failure -> refusals.send(answer)
            }
            held.update { it.copy(adding = false) }
        }
    }
}
