package app.aaru.data.sports

import app.aaru.api.generated.DefaultApi
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.library.ShelfWrites
import app.aaru.data.session.SessionScoped
import app.aaru.rules.SportRef
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** In memory only, for one session: what the server answers later says the same. */
@Singleton
internal class SportMarkKeeper @Inject constructor(private val api: DefaultApi, private val writes: ShelfWrites) :
    SportMarks,
    SessionScoped {
    private val held = MutableStateFlow(MarksMade())
    override val made: StateFlow<MarksMade> = held.asStateFlow()

    /** Counts what makes an answer still on its way old: a write that began or ended, and a sign-out. */
    private var writings = 0

    /** Counts the sign-outs. */
    private var users = 0

    override suspend fun follow(whom: SportRef, follow: Boolean): CallResult<Unit> = write(
        busy = { whom in following },
        begin = { copy(follows = follows + (whom to follow), following = following + whom) },
        end = { before, done ->
            val now = if (done) follows else follows.putBack(whom, before.follows[whom])
            copy(follows = now, following = following - whom)
        }
    ) {
        if (follow) {
            call({ api.followSport(whom.kind, whom.id) }) { }
        } else {
            call({ api.unfollowSport(whom.kind, whom.id) }) { }
        }
    }

    override suspend fun star(event: String, star: Boolean): CallResult<Unit> = write(
        busy = { event in starring },
        begin = { copy(stars = stars + (event to star), starring = starring + event) },
        end = { before, done ->
            val now = if (done) stars else stars.putBack(event, before.stars[event])
            copy(stars = now, starring = starring - event)
        }
    ) {
        if (star) call({ api.pinSportEvent(event) }) { } else call({ api.unpinSportEvent(event) }) { }
    }

    /**
     * What [read] brings is newer than what was changed here before it was asked for, so [settle] puts the two in
     * line. Another device may have changed the same one since. An answer that a write overtook settles nothing.
     */
    suspend fun <T> settling(read: suspend () -> CallResult<T>, settle: MarksMade.(T) -> MarksMade): CallResult<T> {
        val asked = synchronized(held) { writings }
        val answer = read()
        synchronized(held) {
            val idle = held.value.run { following.isEmpty() && starring.isEmpty() }
            if (answer is CallResult.Done && idle && asked == writings) held.value = held.value.settle(answer.value)
        }
        return answer
    }

    override fun reset() {
        synchronized(held) {
            writings++
            users++
            held.value = MarksMade()
        }
    }

    /** A second tap while the first is on its way changes nothing. */
    private suspend fun write(
        busy: MarksMade.() -> Boolean,
        begin: MarksMade.() -> MarksMade,
        end: MarksMade.(before: MarksMade, done: Boolean) -> MarksMade,
        send: suspend () -> CallResult<Unit>
    ): CallResult<Unit> = writes.outlivingTheScreen {
        val user = users
        val before = synchronized(held) {
            held.value.takeUnless { it.busy() }?.also {
                writings++
                held.value = it.begin()
            }
        } ?: return@outlivingTheScreen CallResult.Done(Unit)
        send().also { answer ->
            val done = answer is CallResult.Done
            synchronized(held) {
                writings++
                // Signed out meanwhile, there is nothing of the last user's to change.
                if (user == users) held.update { it.end(before, done).copy(saved = it.saved + if (done) 1 else 0) }
            }
        }
    }
}

private fun <K> Map<K, Boolean>.putBack(key: K, before: Boolean?): Map<K, Boolean> =
    if (before == null) this - key else this + (key to before)
