package app.aaru.data.links

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.InvitePreview
import app.aaru.api.generated.models.InviteRedeem
import app.aaru.api.generated.models.InviteRedemption
import app.aaru.api.generated.models.ProfileUpdate
import app.aaru.api.generated.models.SharePreview
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.library.ShelfWrites
import app.aaru.data.library.SyncedShelf
import app.aaru.rules.Handle
import java.io.IOException
import javax.inject.Inject
import kotlinx.serialization.SerializationException
import retrofit2.Response

internal class OpenedLinksRepository @Inject constructor(
    private val api: DefaultApi,
    private val synced: SyncedShelf,
    private val writes: ShelfWrites
) : OpenedLinks {
    override suspend fun share(code: String): LinkAnswer<SharePreview> = open { api.getSharePreview(code) }

    override suspend fun invite(code: String): LinkAnswer<InvitePreview> = open { api.getInvitePreview(code) }

    override suspend fun hasHandle(): CallResult<Boolean> =
        call({ api.getMe() }) { answer -> answer.body()?.let { !it.handle.isNullOrEmpty() } }

    override suspend fun claimHandle(handle: String): CallResult<Unit> = writes.outlivingTheScreen {
        call({ api.updateProfile(ProfileUpdate(handle = Handle.normalized(handle))) }) { }
    }

    override suspend fun accept(code: String, addTitle: Boolean): CallResult<InviteRedemption> =
        writes.outlivingTheScreen {
            val answer = call({ api.redeemFriendInvite(code, InviteRedeem(addTitle)) }) { it.body() }
            if (answer is CallResult.Done && answer.value.titleAdded) synced.sync()
            answer
        }

    /** Unlike a [call], it keeps the status: only a 404 means that the link is no good. */
    private suspend fun <T : Any> open(request: suspend () -> Response<T>): LinkAnswer<T> = try {
        val answer = request()
        answer.body()?.let { LinkAnswer.Found(it) } ?: LinkAnswer.NotFound(answer.code())
    } catch (_: IOException) {
        LinkAnswer.NotFound(status = null)
    } catch (_: SerializationException) {
        LinkAnswer.NotFound(status = null)
    }
}
