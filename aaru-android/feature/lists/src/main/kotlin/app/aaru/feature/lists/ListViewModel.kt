package app.aaru.feature.lists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.ListDetail
import app.aaru.api.generated.models.ListItem
import app.aaru.data.CallResult
import app.aaru.data.library.Library
import app.aaru.data.library.Shelf
import app.aaru.data.lists.ListPages
import app.aaru.rules.MediaKind
import app.aaru.rules.RoadmapSection
import app.aaru.rules.WordFilter
import app.aaru.rules.hit
import app.aaru.rules.kind
import app.aaru.rules.sections
import app.aaru.rules.startHere
import app.aaru.shelf.LibraryActions
import app.aaru.shelf.Said
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A title on the list with a kind this version knows. [entry]: the library's own item, when it has the title. */
internal data class Member(val item: ListItem, val kind: MediaKind, val entry: LibraryEntry?) {
    val id: UUID get() = item.title.id
    val hit: CatalogHit get() = item.title.hit
}

/**
 * The list as it came.
 *
 * @property members every title, in the list's order. [matching] are those the words typed leave.
 * @property steps null for a list Aaru did not plan (GRAPH-003). [startsAt] is the title to start with.
 */
internal data class OpenList(
    val name: String,
    val members: List<Member>,
    val matching: List<Member>,
    val steps: List<RoadmapSection>? = null,
    val startsAt: UUID? = null
) {
    /** A roadmap none of whose titles were found still has something to say. */
    val isEmpty: Boolean get() = members.isEmpty() && steps.isNullOrEmpty()

    val byId: Map<UUID, Member> by lazy { members.associateBy { it.id } }
}

/** [list] is null until it first came, and [problem] is why the last read did not. */
internal data class ListState(
    val now: ZonedDateTime,
    val list: OpenList? = null,
    val words: String = "",
    val loading: Boolean = true,
    val problem: CallResult.Failure? = null,
    val pending: Set<UUID> = emptySet()
)

/**
 * The library this device has decides what is in it: what the list says of a title is older than a change
 * made on the title's own page. Before the library has synced, the list's word is all there is.
 */
internal fun openList(detail: ListDetail, shelf: Shelf, words: String): OpenList {
    val library = shelf.entries.associateBy { it.title.id }
    val members = detail.items.mapNotNull { item ->
        val entry = library[item.title.id] ?: item.entry.takeUnless { shelf.synced }
        item.title.kind?.let { Member(item, it, entry) }
    }
    val filter = WordFilter(words)
    val steps = detail.roadmap?.sections(members.map { it.item })
    val statuses = members.associate { it.id to it.entry?.status }
    return OpenList(
        name = detail.name,
        members = members,
        matching = members.filter { filter.matches(it.item.title.title, it.item.title.byline) },
        steps = steps,
        startsAt = steps?.startHere { statuses[it.title.id] }
    )
}

@HiltViewModel(assistedFactory = ListViewModel.Factory::class)
internal class ListViewModel @AssistedInject constructor(
    @Assisted private val id: UUID,
    private val pages: ListPages,
    private val library: Library,
    private val actions: LibraryActions,
    private val clock: Clock
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(id: UUID): ListViewModel
    }

    private data class Held(
        val words: String = "",
        val loading: Boolean = true,
        val problem: CallResult.Failure? = null
    )

    private val held = MutableStateFlow(Held())

    val state: StateFlow<ListState> =
        combine(pages.list(id), library.shelf, held, actions.pending) { detail, shelf, held, pending ->
            ListState(
                now = ZonedDateTime.now(clock),
                list = detail?.let { openList(it, shelf, held.words) },
                words = held.words,
                loading = held.loading,
                problem = held.problem,
                pending = pending
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STAYS_MILLIS), ListState(ZonedDateTime.now(clock)))

    val said: Flow<Said> = actions.said

    fun refresh() {
        viewModelScope.launch { library.sync() }
        viewModelScope.launch {
            held.update { it.copy(loading = true) }
            val answer = pages.read(id)
            held.update { it.copy(loading = false, problem = answer as? CallResult.Failure) }
        }
    }

    fun type(words: String) = held.update { it.copy(words = words) }

    /** To the library. It is on the list either way. */
    fun add(member: Member, status: LibraryStatus) {
        viewModelScope.launch {
            actions.write(member.id, { library.add(member.hit, status) }) {
                Said.Added(member.item.title.title, member.kind, status)
            }
        }
    }

    fun remove(member: Member) {
        val list = state.value.list?.name.orEmpty()
        viewModelScope.launch {
            actions.write(member.id, { pages.remove(id, member.id) }) { Said.OffList(member.item.title.title, list) }
        }
    }

    /** Where it landed says enough. Each move is a write of its own, so one can follow another at once. */
    fun move(member: Member, before: UUID?) {
        viewModelScope.launch { actions.write(UUID.randomUUID(), { pages.move(id, member.id, before) }) { null } }
    }
}
