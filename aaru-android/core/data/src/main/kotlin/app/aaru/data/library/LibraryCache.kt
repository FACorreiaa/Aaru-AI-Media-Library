package app.aaru.data.library

import app.aaru.api.AaruJson
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.MediaType
import java.util.UUID
import javax.inject.Inject

/** The last synced library on the device, so the shelf shows before the network answers, and without it. */
internal class LibraryCache @Inject constructor(private val dao: LibraryDao) {
    data class Snapshot(val entries: List<LibraryEntry>, val token: String?)

    /** Throws when a row cannot be read: part of a library is worse than asking for all of it again. */
    suspend fun load(): Snapshot =
        Snapshot(dao.entries().map { AaruJson.decodeFromString<LibraryEntry>(it) }, dao.token())

    /**
     * [everything] is the whole shelf. While it holds a type this version does not know, no token is
     * kept: that entry cannot be written, and the version that knows it has to be sent it again.
     */
    suspend fun save(everything: Map<UUID, LibraryEntry>, changed: Set<UUID>, token: String?) {
        val kept = changed.mapNotNull(everything::get).filter { it.title.type != MediaType.unknown }
        val complete = everything.values.none { it.title.type == MediaType.unknown }
        dao.save(
            changed = kept.map { CachedEntry(it.id.toString(), AaruJson.encodeToString(it)) },
            deleted = (changed - kept.mapTo(mutableSetOf()) { it.id }).map(UUID::toString),
            token = token.takeIf { complete }
        )
    }

    suspend fun clear() = dao.clear()
}
