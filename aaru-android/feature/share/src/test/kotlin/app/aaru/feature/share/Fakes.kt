package app.aaru.feature.share

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.InvitePreview
import app.aaru.api.generated.models.InviteRedemption
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.SharePreview
import app.aaru.api.generated.models.SportSettings
import app.aaru.data.CallResult
import app.aaru.data.library.Library
import app.aaru.data.library.NowWrite
import app.aaru.data.library.Shelf
import app.aaru.data.links.LinkAnswer
import app.aaru.data.links.OpenedLinks
import app.aaru.data.sports.SportsHere
import app.aaru.rules.NowItem
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

/** A server whose answers a test sets. [asked] is what was asked of it, in order. */
internal class FakeLinks : OpenedLinks {
    val asked = mutableListOf<String>()
    var share: LinkAnswer<SharePreview> = LinkAnswer.Found(sharedTitle)
    var invite: LinkAnswer<InvitePreview> = LinkAnswer.Found(invitation)
    var hasHandle: CallResult<Boolean> = CallResult.Done(true)
    var claimed: CallResult<Unit> = CallResult.Done(Unit)
    var accepted: CallResult<InviteRedemption> = CallResult.Done(InviteRedemption(ana, titleAdded = true))

    /** Holds an accept until it is completed. */
    var gate = CompletableDeferred(Unit)

    override suspend fun share(code: String) = share.also { asked += "share $code" }

    override suspend fun invite(code: String) = invite.also { asked += "invite $code" }

    override suspend fun hasHandle() = hasHandle

    override suspend fun claimHandle(handle: String) = claimed.also { asked += "claim $handle" }

    override suspend fun accept(code: String, addTitle: Boolean): CallResult<InviteRedemption> {
        asked += "accept $code $addTitle"
        gate.await()
        return accepted
    }
}

internal class FakeHere : SportsHere {
    var answer = SportSettings(available = true)
    override val setting = MutableStateFlow<SportSettings?>(null)

    override suspend fun look(): CallResult<Unit> {
        setting.value = answer
        return CallResult.Done(Unit)
    }

    override suspend fun watchIn(country: String?) = error("not from a link")
}

/** Takes what is added to it. */
internal class FakeLibrary : Library {
    val added = mutableListOf<String>()
    var gate = CompletableDeferred(Unit)
    var failure: CallResult.Failure? = null
    override val shelf = MutableStateFlow(Shelf())

    override suspend fun add(hit: CatalogHit, status: LibraryStatus): CallResult<LibraryEntry> {
        added += "${hit.title} ${hit.year} ${hit.ids.tmdb} $status"
        gate.await()
        return failure ?: CallResult.Done(entry(arrival, status))
    }

    override suspend fun sync() = error("not from a link")

    override suspend fun write(item: NowItem, step: NowWrite) = error("not from a link")

    override suspend fun markWatched(entry: LibraryEntry) = error("not from a link")

    override suspend fun remove(id: UUID) = error("not from a link")

    override suspend fun undo(action: UUID) = error("not from a link")

    override suspend fun watching() = error("not from a link")
}
