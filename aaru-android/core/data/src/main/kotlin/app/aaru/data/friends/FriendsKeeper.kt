package app.aaru.data.friends

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.ActivityPage
import app.aaru.api.generated.models.FriendRequestCreate
import app.aaru.api.generated.models.ProfileUpdate
import app.aaru.api.generated.models.SocialUserView
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.di.ApplicationScope
import app.aaru.data.session.SessionScoped
import app.aaru.rules.Handle
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What an answer does to the page. */
private typealias Change = (FriendsState) -> FriendsState

@Singleton
internal class FriendsKeeper @Inject constructor(
    private val api: DefaultApi,
    @param:ApplicationScope private val scope: CoroutineScope
) : Friends,
    SessionScoped {
    private val held = MutableStateFlow(FriendsState())
    override val state: StateFlow<FriendsState> = held.asStateFlow()

    private val lock = Any()

    /** A page read while somebody is being blocked would bring their rows back. */
    private val calls = Mutex()

    /** Moves with a sign-out, after which what was on its way is another account's. */
    private var account = 0

    override suspend fun refresh() {
        val asker = claim({ !it.isLoading }) { it.copy(isLoading = true, problem = null) } ?: return
        scope.async {
            calls.withLock { read(asker) }
            land(asker) { it.copy(isLoading = false) }
        }.await()
    }

    override suspend fun act(act: FriendAct): Boolean {
        val asker =
            claim({ it.working == null }) { it.copy(working = act, news = null, problem = null) } ?: return false
        return scope.async {
            calls.withLock {
                val answer = send(act)
                land(asker) { state ->
                    when (answer) {
                        is CallResult.Done -> answer.value(state)
                        is CallResult.Failure -> state.copy(problem = FriendsProblem(act, answer))
                    }.copy(working = null)
                }
                val isDone = answer is CallResult.Done
                if (isDone && act != FriendAct.Earlier) read(asker)
                isDone
            }
        }.await()
    }

    override fun reset(): Unit = synchronized(lock) {
        account++
        held.value = FriendsState()
    }

    /** People come whole or not at all: a list that is missing would read as having nobody in it. */
    private suspend fun read(asker: Int) = coroutineScope {
        val lately = async { call({ api.listFriendActivity() }) { it.body() } }
        val people = people()
        land(asker) { state ->
            when (people) {
                is CallResult.Done -> state.copy(people = people.value)
                is CallResult.Failure -> state.copy(problem = FriendsProblem(act = null, people))
            }
        }
        val page = lately.await()
        land(asker) { state ->
            when (page) {
                is CallResult.Done -> state.copy(lately = Lately().with(page.value))
                is CallResult.Failure -> state.copy(problem = state.problem ?: FriendsProblem(act = null, page))
            }
        }
    }

    private suspend fun people(): CallResult<People> = try {
        coroutineScope {
            val me = async { call({ api.getMe() }) { it.body() } }
            val friends = async { call({ api.listFriends() }) { it.body() } }
            val requests = async { call({ api.listFriendRequests() }) { it.body() } }
            val blocks = async { call({ api.listBlocks() }) { it.body() } }
            val asked = requests.await().orStop()
            CallResult.Done(
                People(
                    handle = me.await().orStop().handle?.ifEmpty { null },
                    friends = friends.await().orStop().items,
                    incoming = asked.incoming,
                    outgoing = asked.outgoing,
                    blocked = blocks.await().orStop().items
                )
            )
        }
    } catch (stopped: Stopped) {
        stopped.why
    }

    private suspend fun send(act: FriendAct): CallResult<Change> = when (act) {
        is FriendAct.ChooseHandle -> {
            val handle = Handle.normalized(act.handle)
            call({ api.updateProfile(ProfileUpdate(handle = handle)) }) {
                change { state -> state.copy(people = state.people?.copy(handle = handle)) }
            }
        }

        is FriendAct.Ask -> call({ api.sendFriendRequest(FriendRequestCreate(Handle.normalized(act.handle))) }) {
            it.body()?.let(::asked)
        }

        is FriendAct.Accept -> call({ api.acceptFriendRequest(act.request.id) }) { answer ->
            answer.body()?.let { user ->
                change { it.without(act.request.id).copy(news = FriendsNews.Friends(user)) }
            }
        }

        is FriendAct.Withdraw -> call({ api.withdrawFriendRequest(act.request.id) }) {
            change { it.without(act.request.id) }
        }

        is FriendAct.Remove -> call({ api.removeFriend(act.friend.userId) }) {
            change { it.withoutPerson(act.friend.userId) }
        }

        is FriendAct.Block -> call({ api.blockUser(act.person.userId) }) {
            change { it.withoutPerson(act.person.userId) }
        }

        is FriendAct.Unblock -> call({ api.unblockUser(act.person.userId) }) {
            change { state -> state.copy(people = state.people?.let { it.copy(blocked = it.blocked - act.person) }) }
        }

        FriendAct.Earlier -> call({ api.listFriendActivity(held.value.lately.next) }) { answer ->
            answer.body()?.let { page -> change { it.copy(lately = it.lately.with(page)) } }
        }
    }

    /** Whom it is done for, or null when it has to wait its turn. */
    private fun claim(isFree: (FriendsState) -> Boolean, change: Change): Int? = synchronized(lock) {
        account.takeIf { isFree(held.value) }?.also { held.value = change(held.value) }
    }

    /** Nothing from before a sign-out is shown after it. */
    private fun land(asker: Int, change: Change) = synchronized(lock) {
        if (asker == account) held.value = change(held.value)
    }
}

private class Stopped(val why: CallResult.Failure) : Exception()

private fun <T> CallResult<T>.orStop(): T = when (this) {
    is CallResult.Done -> value
    is CallResult.Failure -> throw Stopped(this)
}

/** Names a change's type, which a lambda inside a lambda does not have. */
private fun change(with: Change): Change = with

/** Asking somebody who had asked the user makes them friends at once. */
private fun asked(view: SocialUserView): Change = {
    val isFriend = view.relationship == SocialUserView.Relationship.friend
    it.copy(news = if (isFriend) FriendsNews.Friends(view.user) else FriendsNews.Asked(view.user))
}

private fun FriendsState.without(request: UUID) = copy(
    people = people?.let { all ->
        all.copy(
            incoming = all.incoming.filter {
                it.id != request
            },
            outgoing = all.outgoing.filter { it.id != request }
        )
    }
)

/** At once, and not only when the page is read again, which may fail: nothing of theirs is left to see. */
private fun FriendsState.withoutPerson(id: UUID) = copy(
    people = people?.let { all ->
        all.copy(
            friends = all.friends.filter { it.userId != id },
            incoming = all.incoming.filter { it.user.userId != id },
            outgoing = all.outgoing.filter { it.user.userId != id }
        )
    },
    lately = lately.copy(rows = lately.rows.filter { it.user.userId != id })
)

/** Days change between two pages, and a row in both is shown once. */
private fun Lately.with(page: ActivityPage) = Lately((rows + page.items).distinctBy { it.id }, page.nextBefore)
