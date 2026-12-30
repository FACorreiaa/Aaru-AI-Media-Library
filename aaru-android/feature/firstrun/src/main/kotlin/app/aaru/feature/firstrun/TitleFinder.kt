package app.aaru.feature.firstrun

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.CatalogHit
import app.aaru.data.CallResult
import app.aaru.data.catalog.CatalogSearch
import app.aaru.rules.MediaKind
import app.aaru.rules.key
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest

/** What a picker's search has come to. */
internal sealed interface Found {
    /** Nothing is asked: the rows show. */
    data object Nothing : Found

    data object Searching : Found

    data class Titles(val text: String, val hits: List<CatalogHit>) : Found

    data class Failed(val why: CallResult.Failure) : Found
}

/** The search field of a picker. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class TitleFinder @Inject constructor(private val catalog: CatalogSearch) : ViewModel() {
    private data class Asked(val text: String, val kind: MediaKind)

    private val asked = MutableStateFlow<Asked?>(null)

    /** A new letter drops the search before it, whose titles stay until there is another answer. */
    val found: StateFlow<Found> = asked.transformLatest { now ->
        if (now == null) {
            emit(Found.Nothing)
        } else {
            if (shown !is Found.Titles) emit(Found.Searching)
            delay(PAUSE_MILLIS)
            emit(
                when (val answer = catalog.search(now.text, now.kind)) {
                    is CallResult.Failure -> Found.Failed(answer)
                    is CallResult.Done -> Found.Titles(now.text, answer.value.items.distinctBy { it.key })
                }
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), Found.Nothing)

    private val shown: Found get() = found.value

    /** One letter would match everything. */
    fun find(text: String, kind: MediaKind) {
        val words = text.trim()
        asked.value = if (words.length < SHORTEST) null else Asked(words, kind)
    }

    private companion object {
        const val SHORTEST = 2
        const val PAUSE_MILLIS = 300L
    }
}
