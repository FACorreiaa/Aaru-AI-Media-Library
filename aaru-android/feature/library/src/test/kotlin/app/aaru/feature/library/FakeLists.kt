package app.aaru.feature.library

import app.aaru.api.generated.models.ListSummary
import app.aaru.api.generated.models.MediaRef
import app.aaru.data.lists.Lists
import app.aaru.data.lists.ListsIndex
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeLists(vararg lists: ListSummary) : Lists {
    override val index = MutableStateFlow(ListsIndex(lists.toList()))
    var reads = 0

    override suspend fun refresh() {
        reads += 1
    }

    override suspend fun create(name: String) = error("not from here")

    override suspend fun rename(id: UUID, name: String) = error("not from here")

    override suspend fun delete(id: UUID) = error("not from here")

    override suspend fun holding(ref: MediaRef) = error("not from here")
}

private val made = OffsetDateTime.parse("2026-12-24T09:00:00Z")

internal val friday = ListSummary(UUID(8, 1), "Friday nights", 6, made, made)
internal val bookClub = ListSummary(UUID(8, 2), "Book club", 0, made, made)
