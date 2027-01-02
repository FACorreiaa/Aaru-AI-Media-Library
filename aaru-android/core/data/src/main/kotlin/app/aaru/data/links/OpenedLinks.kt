package app.aaru.data.links

import app.aaru.api.generated.models.InvitePreview
import app.aaru.api.generated.models.InviteRedemption
import app.aaru.api.generated.models.SharePreview
import app.aaru.data.CallResult

/** What a link leads to. */
public sealed interface LinkAnswer<out T> {
    public data class Found<T>(val value: T) : LinkAnswer<T>

    /** [status] is the server's, null when it was not reached or not understood. */
    public data class NotFound(val status: Int?) : LinkAnswer<Nothing>
}

/** Invites and shared things, opened from their links (SOC-002, SHR-002). Both are read signed in or not. */
public interface OpenedLinks {
    public suspend fun share(code: String): LinkAnswer<SharePreview>

    public suspend fun invite(code: String): LinkAnswer<InvitePreview>

    /** Whether the signed-in user has the name that friends know them by. */
    public suspend fun hasHandle(): CallResult<Boolean>

    public suspend fun claimHandle(handle: String): CallResult<Unit>

    /** Makes the sender a friend, and with [addTitle] plans the invite's title. It goes on when its page closes. */
    public suspend fun accept(code: String, addTitle: Boolean): CallResult<InviteRedemption>
}
