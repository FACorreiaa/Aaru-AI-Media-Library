package app.aaru.api

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.ChatHint
import app.aaru.api.generated.models.ChatTurnRequest
import java.net.HttpURLConnection
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One chat with Aaru (ASK-009; iOS: `ChatThread`): made with the first question, then asked each one
 * after it. It knows nothing of what is on the screen. A chat goes on for 15 minutes after its last
 * question, and only [reopen] ends it.
 */
public class ChatThread(
    internal val api: DefaultApi,
    private val turns: ChatTurns,
    private val busyWait: Duration = 1.seconds,
    private val now: () -> Instant = Instant::now
) {
    private val lock = Any()
    private val starting = Mutex()
    private var chat: UUID? = null
    private var lastUsed = now()

    /** Moves when the chat is another one: a question from before must not touch it afterwards. */
    private var generation = 0

    /** The chat the next question goes to, once there is one. */
    public val current: UUID? get() = synchronized(lock) { chat }

    /** For when the card opens. False: the chat was left for over 15 minutes, and the next question starts another. */
    public fun reopen(): Boolean = synchronized(lock) {
        val goesOn = chat == null || now() <= lastUsed.plus(IDLE_MINUTES, ChronoUnit.MINUTES)
        if (!goesOn) chat = null
        goesOn
    }

    /** Goes on with a chat from the history (ASK-011), whose 15 minutes start again. */
    public fun adopt(id: UUID): Unit = synchronized(lock) {
        generation++
        chat = id
        lastUsed = now()
    }

    /** Forgets the chat: New chat, signing out and Delete my chats. */
    public fun reset(): Unit = synchronized(lock) {
        generation++
        chat = null
    }

    /**
     * Asks when collected, each time it is. Gives the reply after every frame; the last one is no longer
     * [ChatReply.State.Working]. It never fails. To stop collecting stops the answer.
     */
    public fun ask(question: String, hint: ChatHint? = null, files: List<UUID> = emptyList()): Flow<ChatReply> = flow {
        touch()
        val turn = ChatTurnRequest(question, hint, files.ifEmpty { null })
        converse(turn, synchronized(lock) { generation })
    }.onCompletion { touch() }

    private fun touch() = synchronized(lock) { lastUsed = now() }

    private fun isStale(started: Int) = synchronized(lock) { started != generation }

    private suspend fun FlowCollector<ChatReply>.converse(turn: ChatTurnRequest, started: Int) {
        val tries = ChatTries(hasFiles = turn.attachments != null)
        var again = true
        while (again) {
            again = when (val to = chatFor(started)) {
                is Destination.Nowhere -> {
                    emit(to.reply)
                    false
                }

                is Destination.Chat -> {
                    answer(to.id, turn, started)?.let { goesOn(tries, it, to.id) } ?: false
                }
            }
        }
    }

    /** Whether to ask again after [refused]; if not, the reply ends here. */
    private suspend fun FlowCollector<ChatReply>.goesOn(
        tries: ChatTries,
        refused: TurnEvent.Refused,
        id: UUID
    ): Boolean {
        val problem = tries.end(refused)
        when {
            problem != null -> emit(ChatReply().failed(problem))

            refused.status == HttpURLConnection.HTTP_CONFLICT -> delay(busyWait)

            // A refusal from a chat that is no longer this one says nothing about the one there is now.
            else -> synchronized(lock) { if (chat == id) chat = null }
        }
        return problem == null
    }

    /** Passes the answer on, unless the server refuses the question: then that is given back. */
    private suspend fun FlowCollector<ChatReply>.answer(
        id: UUID,
        turn: ChatTurnRequest,
        started: Int
    ): TurnEvent.Refused? {
        var refused: TurnEvent.Refused? = null
        var reply = ChatReply()
        emitAll(
            turns.ask(id, turn).transformWhile { event ->
                when {
                    isStale(started) -> reply = reply.cancelled()
                    event is TurnEvent.Framed -> reply = reply.with(event.frame)
                    event is TurnEvent.Refused -> refused = event
                    event is TurnEvent.Unreachable -> reply = reply.failed(ChatProblem.Unreachable)
                    event is TurnEvent.Ended -> reply = reply.cutOff()
                }
                if (refused == null) emit(reply)
                refused == null && reply.state == ChatReply.State.Working
            }
        )
        return refused
    }

    /** The chat to use, made when there is none. One at a time: a file and a question must not make one each. */
    internal suspend fun chatFor(started: Int = synchronized(lock) { generation }): Destination = starting.withLock {
        touch()
        val known = synchronized(lock) { chat.takeIf { started == generation } }
        val found = when {
            known != null -> Destination.Chat(known)
            isStale(started) -> Destination.Nowhere(ChatReply().cancelled())
            else -> api.startChat()
        }
        synchronized(lock) {
            when {
                started != generation -> Destination.Nowhere(ChatReply().cancelled())
                else -> found.also { if (it is Destination.Chat) chat = it.id }
            }
        }
    }

    private companion object {
        const val IDLE_MINUTES = 15L
    }
}
