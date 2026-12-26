package app.aaru.feature.search

import app.aaru.api.generated.models.ListDetail
import app.aaru.api.generated.models.MediaRef
import app.aaru.data.CallResult
import app.aaru.data.lists.ListPages
import app.aaru.data.lists.Lists
import app.aaru.data.lists.ListsIndex
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Notes what it was asked. A write waits for [gate] and then ends with [failure], or well. */
internal class FakeLists(index: ListsIndex = ListsIndex(), detail: ListDetail? = null) :
    Lists,
    ListPages {
    override val index = MutableStateFlow(index)
    val detail = MutableStateFlow(detail)
    val asked = mutableListOf<String>()
    var gate = CompletableDeferred(Unit)
    var failure: CallResult.Failure? = null
    var holds = emptySet<UUID>()

    private suspend fun <T> answer(what: String, result: T): CallResult<T> {
        asked += what
        gate.await()
        return failure ?: CallResult.Done(result)
    }

    override suspend fun refresh() {
        asked += "refresh"
    }

    override suspend fun create(name: String) = answer("create $name", bookClub.copy(name = name))

    override suspend fun rename(id: UUID, name: String) = answer("rename $name", bookClub.copy(id = id, name = name))

    override suspend fun delete(id: UUID) = answer("delete $id", Unit)

    override suspend fun holding(ref: MediaRef) = CallResult.Done(holds)

    override fun list(id: UUID): Flow<ListDetail?> = detail

    override suspend fun read(id: UUID) = answer("read", detail.value ?: bookClub)

    override suspend fun add(id: UUID, ref: MediaRef) = answer("add to $id", bookClub)

    override suspend fun remove(id: UUID, title: UUID) = answer("remove $title", bookClub)

    override suspend fun move(id: UUID, title: UUID, before: UUID?) = answer("move $title before $before", bookClub)
}

private val made = OffsetDateTime.parse("2026-12-24T09:00:00Z")

internal val bookClub = ListDetail(UUID(0, 9), "Book club", emptyList(), emptyList(), made, made)
