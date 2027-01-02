package app.aaru.data.friends

import app.aaru.api.generated.models.ActivityItem
import app.aaru.api.generated.models.FriendRequest
import app.aaru.api.generated.models.SocialUser
import app.aaru.data.CallResult
import java.time.OffsetDateTime
import kotlinx.coroutines.flow.StateFlow

/** Friends, requests both ways, blocks, and what friends did lately (SOC-001, SOC-003). One copy for the app. */
public interface Friends {
    public val state: StateFlow<FriendsState>

    public suspend fun refresh()

    /** One at a time. True once it is done, which it is also when its page closes. */
    public suspend fun act(act: FriendAct): Boolean
}

/** What a tap does. Nobody is told of any of it, except of a request, which the other one sees. */
public sealed interface FriendAct {
    /** The name that friends know the user by. Without one there is nothing social. */
    public data class ChooseHandle(val handle: String) : FriendAct

    /** Asks somebody by their exact handle. Nobody can be looked for or browsed. */
    public data class Ask(val handle: String) : FriendAct

    public data class Accept(val request: FriendRequest) : FriendAct

    /** Declines one that came, or cancels one the user sent. */
    public data class Withdraw(val request: FriendRequest) : FriendAct

    public data class Remove(val friend: SocialUser) : FriendAct

    public data class Block(val person: SocialUser) : FriendAct

    public data class Unblock(val person: SocialUser) : FriendAct

    /** The page of [Lately] before the last one shown. */
    public data object Earlier : FriendAct
}

/** @property handle the user's own, null while they have none. */
public data class People(
    val handle: String?,
    val friends: List<SocialUser> = emptyList(),
    val incoming: List<FriendRequest> = emptyList(),
    val outgoing: List<FriendRequest> = emptyList(),
    val blocked: List<SocialUser> = emptyList()
)

/** Two weeks of what friends watched and finished, newest first. [next] is where the page before starts. */
public data class Lately(val rows: List<ActivityItem> = emptyList(), val next: OffsetDateTime? = null)

/** What came of an act, where it needs saying. */
public sealed interface FriendsNews {
    public data class Asked(val user: SocialUser) : FriendsNews

    public data class Friends(val user: SocialUser) : FriendsNews
}

/** @property act what did not happen, or null when the page could not be read. */
public data class FriendsProblem(val act: FriendAct?, val why: CallResult.Failure)

/**
 * @property people null until they were read once.
 * @property working the act on its way.
 */
public data class FriendsState(
    val people: People? = null,
    val lately: Lately = Lately(),
    val isLoading: Boolean = false,
    val working: FriendAct? = null,
    val news: FriendsNews? = null,
    val problem: FriendsProblem? = null
)
