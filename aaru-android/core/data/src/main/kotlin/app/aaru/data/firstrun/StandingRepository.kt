package app.aaru.data.firstrun

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.AISharing
import app.aaru.api.generated.models.AISharingUpdate
import app.aaru.api.generated.models.Me
import app.aaru.api.generated.models.OnboardingFinish
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.di.AccountStore
import app.aaru.data.di.ApplicationScope
import app.aaru.data.session.SessionScoped
import app.aaru.data.session.attempt
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Both answers come with `GET /v1/me`, so one class asks for it and holds them (iOS: `OnboardingGate`, `AISharingModel`). */
@Singleton
internal class StandingRepository @Inject constructor(
    private val api: DefaultApi,
    @param:AccountStore private val store: DataStore<Preferences>,
    @param:ApplicationScope private val scope: CoroutineScope
) : FirstRun,
    AiSharing,
    SessionScoped {
    private val held = MutableStateFlow(Standing())
    private val lock = Any()

    /** Which account this is about: what comes in for an earlier one is dropped. */
    private var session = 0
    private var asked = false
    private var isPutOff = false

    /** Moves when an answer to AI sharing leaves and when it is in, so a look from before says nothing of it. */
    private var answers = 0

    /** The store is read and written in the order that was asked for, so a sign-out comes before the next check. */
    private val turns = Mutex()

    /** How long the launch waits before it opens the app anyway. */
    internal var patience: Duration = 5.seconds

    override val standing: StateFlow<Standing> = held.asStateFlow()

    override fun check() {
        val now = synchronized(lock) {
            if (asked) return
            asked = true
            session
        }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val known = turns.withLock { attempt { store.data.first()[DONE] } } == true
            if (known) keep(now) { it.copy(firstRun = FirstRunStands.Done) }
            read(now, known)
        }
    }

    private suspend fun read(now: Int, known: Boolean) {
        val me = withTimeoutOrNull(patience) { attempt { api.getMe().body() } }
        // A server from before the first run says nothing of it, and has none.
        val pending = me?.onboardingPending == true
        // From now on this device opens the account without waiting.
        if (me != null && !pending) {
            turns.withLock { if (synchronized(lock) { now == session }) attempt { store.edit { it[DONE] = true } } }
        }
        keep(now) {
            it.copy(
                firstRun = if (pending && !known && !isPutOff) FirstRunStands.Pending else FirstRunStands.Done,
                sharing = me?.sharing ?: it.sharing
            )
        }
    }

    override fun putOff() = synchronized(lock) {
        isPutOff = true
        held.value = held.value.copy(firstRun = FirstRunStands.Done)
    }

    override fun finish(skipped: Boolean) {
        synchronized(lock) {
            if (held.value.firstRun != FirstRunStands.Pending) return
            held.value = held.value.copy(firstRun = FirstRunStands.Done)
        }
        // Not told, the server still has it to do, and the next launch shows it again.
        scope.launch { attempt { api.finishOnboarding(OnboardingFinish(skipped)) } }
    }

    override suspend fun look(): CallResult<Unit> {
        val (now, before) = synchronized(lock) { session to answers }
        return call({ api.getMe() }) { answer ->
            answer.body()?.let { me ->
                synchronized(lock) { if (answers == before) keep(now) { it.copy(sharing = me.sharing) } }
            }
        }
    }

    /** Leaving the page right after the tap must not take the answer back, so it outlives the screen that gave it. */
    override suspend fun answer(allowed: Boolean): CallResult<Unit> =
        scope.async(start = CoroutineStart.UNDISPATCHED) { send(allowed) }.await()

    private suspend fun send(allowed: Boolean): CallResult<Unit> {
        val now = synchronized(lock) {
            answers++
            session
        }
        return call({ api.setAISharing(AISharingUpdate(allowed)) }) { answer ->
            answer.body()?.let { said ->
                synchronized(lock) {
                    answers++
                    keep(now) { it.copy(sharing = said.state) }
                }
            }
        }
    }

    override fun refused() = synchronized(lock) {
        if (held.value.sharing != AISharing.State.declined) {
            held.value = held.value.copy(sharing = AISharing.State.unanswered)
        }
    }

    private fun keep(now: Int, change: (Standing) -> Standing) = synchronized(lock) {
        if (now == session) held.value = change(held.value)
    }

    override fun reset() {
        synchronized(lock) {
            session++
            asked = false
            isPutOff = false
            held.value = Standing()
        }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            turns.withLock { attempt { store.edit { it.remove(DONE) } } }
        }
    }

    private companion object {
        val DONE = booleanPreferencesKey("first_run.done")
    }
}

/** Left out, it has not been answered. */
private val Me.sharing: AISharing.State get() = aiSharing?.state ?: AISharing.State.unanswered
