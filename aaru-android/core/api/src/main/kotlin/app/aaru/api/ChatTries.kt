package app.aaru.api

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.ChatStatus
import java.io.IOException
import java.net.HttpURLConnection
import java.util.UUID
import kotlinx.serialization.SerializationException

/** The chat a question goes to, or the reply that ends here because there is none. */
internal sealed interface Destination {
    data class Chat(val id: UUID) : Destination

    data class Nowhere(val reply: ChatReply) : Destination
}

internal suspend fun DefaultApi.startChat(): Destination {
    val problem = try {
        val answer = createChat()
        answer.body()?.let { return Destination.Chat(it.id) }
        answer.errorBody()?.string()?.let(::errorOf)?.let { ChatProblem.Said(it.message, it.code) }
    } catch (_: IOException) {
        null
    } catch (_: SerializationException) {
        null
    }
    return Destination.Nowhere(ChatReply().failed(problem ?: ChatProblem.Unreachable))
}

/** What the server has of the assistant; null when it did not say. */
public suspend fun ChatThread.status(): ChatStatus? = try {
    api.getChatStatus().body()
} catch (_: IOException) {
    null
} catch (_: SerializationException) {
    null
}

/**
 * How often one question is asked again: once in a new chat when its own is gone, and until the third
 * time of a chat that is still answering. Files belong to the chat they went into, so with [hasFiles] a
 * new one would not have them.
 */
internal class ChatTries(private val hasFiles: Boolean) {
    private var startedOver = false
    private var busy = 0

    /** What ends the question after [refused], or null to ask it again. */
    fun end(refused: TurnEvent.Refused): ChatProblem? = when (refused.status) {
        HttpURLConnection.HTTP_NOT_FOUND -> gone(refused)
        HttpURLConnection.HTTP_CONFLICT -> if (++busy < BUSY_TRIES) null else ChatProblem.Busy
        else -> refused.why
    }

    private fun gone(refused: TurnEvent.Refused): ChatProblem? = when {
        hasFiles -> {
            ChatProblem.FilesGone
        }

        startedOver -> {
            refused.why
        }

        else -> {
            startedOver = true
            null
        }
    }

    private val TurnEvent.Refused.why get() = problem ?: ChatProblem.Unreachable

    private companion object {
        const val BUSY_TRIES = 3
    }
}
