package app.aaru.feature.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.Listen
import app.aaru.api.generated.models.ListenTopItemsInner
import app.aaru.data.CallResult
import app.aaru.data.listens.Listens
import app.aaru.rules.ListenRank
import app.aaru.rules.ListenSpan
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.OffsetDateTime
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Music's listens (MUS-008). */
internal data class ListensState(val recent: RecentState = RecentState(), val top: TopState = TopState()) {
    val loading: Boolean get() = recent.loading || top.loading
}

/**
 * What was played, newest first.
 *
 * @property listens null until the first page came.
 * @property next where the page after begins. Null on the last one.
 * @property problem why the last read did not come. What is there is then from before.
 * @property noMore the page after was asked for and did not come.
 */
internal data class RecentState(
    val listens: List<Listen>? = null,
    val next: OffsetDateTime? = null,
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val problem: CallResult.Failure? = null,
    val noMore: Boolean = false
)

/** @property rows null until they came for this [rank] and [span]. */
internal data class TopState(
    val rank: ListenRank = ListenRank.Artists,
    val span: ListenSpan = ListenSpan.Month,
    val rows: List<ListenTopItemsInner>? = null,
    val loading: Boolean = true,
    val problem: CallResult.Failure? = null
)

@HiltViewModel
internal class ListensViewModel @Inject constructor(private val listens: Listens) : ViewModel() {
    private val held = MutableStateFlow(ListensState())
    val state: StateFlow<ListensState> = held.asStateFlow()

    private var reading: Job? = null
    private var ranking: Job? = null

    /** Reads both on the first look, and [anew] each time the user turns to them. */
    fun open(anew: Boolean) {
        if (anew || reading == null) refresh()
    }

    /** Both again, from the newest. What is there stays until they come. */
    fun refresh() {
        read()
        rank()
    }

    fun read() {
        // Also stops an older page on its way, which would land under the new list.
        reading?.cancel()
        recent { it.copy(loading = true, loadingMore = false) }
        reading = viewModelScope.launch {
            when (val answer = listens.recent()) {
                is CallResult.Done -> recent { RecentState(answer.value.items, answer.value.next, loading = false) }
                is CallResult.Failure -> recent { it.copy(loading = false, problem = answer) }
            }
        }
    }

    fun more() {
        val next = held.value.recent.next
        if (next == null || reading?.isActive == true) return
        recent { it.copy(loadingMore = true, noMore = false) }
        reading = viewModelScope.launch {
            val page = (listens.recent(next) as? CallResult.Done)?.value
            recent {
                if (page == null) {
                    it.copy(loadingMore = false, noMore = true)
                } else {
                    val all = (it.listens.orEmpty() + page.items).distinctBy { listen -> listen.id }
                    it.copy(listens = all, next = page.next, loadingMore = false)
                }
            }
        }
    }

    /** Ranks something else, or over another time. */
    fun choose(rank: ListenRank = held.value.top.rank, span: ListenSpan = held.value.top.span) {
        if (rank == held.value.top.rank && span == held.value.top.span) return
        held.update { it.copy(top = TopState(rank, span)) }
        rank()
    }

    fun rank() {
        ranking?.cancel()
        top { it.copy(loading = true) }
        ranking = viewModelScope.launch {
            when (val answer = held.value.top.run { listens.top(rank, span) }) {
                is CallResult.Done -> top { it.copy(rows = answer.value, loading = false, problem = null) }
                is CallResult.Failure -> top { it.copy(loading = false, problem = answer) }
            }
        }
    }

    private fun recent(change: (RecentState) -> RecentState) = held.update { it.copy(recent = change(it.recent)) }

    private fun top(change: (TopState) -> TopState) = held.update { it.copy(top = change(it.top)) }
}
