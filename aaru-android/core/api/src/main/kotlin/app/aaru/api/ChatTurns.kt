package app.aaru.api

import app.aaru.api.generated.models.ChatTurnRequest
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** What comes back for one question: frames and then [Ended], or one of the other two alone. */
internal sealed interface TurnEvent {
    data class Framed(val frame: ChatFrame) : TurnEvent

    /** [problem] is null when the refusal could not be read. */
    data class Refused(val status: Int, val problem: ChatProblem.Said?) : TurnEvent

    data object Unreachable : TurnEvent

    /** The stream closed, or broke. */
    data object Ended : TurnEvent
}

/**
 * `POST /v1/chats/{id}/turns`, read as it is written. The generated client would wait for the whole
 * answer. [http] is the session's own client.
 */
public class ChatTurns(private val server: HttpUrl, private val http: Call.Factory) {
    /** Sends the question when collected. To stop collecting ends the call, and with it the server's work. */
    internal fun ask(chat: UUID, turn: ChatTurnRequest): Flow<TurnEvent> = callbackFlow {
        val url = server.newBuilder().addPathSegments("v1/chats/$chat/turns").build()
        val body = AaruJson.encodeToString(turn).toRequestBody("application/json".toMediaType())
        val call = http.newCall(Request.Builder().url(url).post(body).build())
        call.enqueue(Reading(channel))
        awaitClose { call.cancel() }
    }
}

/** Reads the answer on OkHttp's thread for it. Sending to a channel nobody reads any more does nothing. */
private class Reading(private val to: SendChannel<TurnEvent>) : Callback {
    override fun onFailure(call: Call, e: IOException) = end(TurnEvent.Unreachable)

    override fun onResponse(call: Call, response: Response) = end(
        try {
            response.use { if (it.isSuccessful) frames(it) else refusal(it) }
        } catch (_: IOException) {
            TurnEvent.Ended
        }
    )

    private fun end(event: TurnEvent) {
        to.trySendBlocking(event)
        to.close()
    }

    private fun frames(response: Response): TurnEvent {
        val parser = ChatFrameParser()
        val bytes = ByteArray(CHUNK)
        val stream = response.body.byteStream()
        while (true) {
            val length = stream.read(bytes)
            if (length < 0) return TurnEvent.Ended
            parser.consume(bytes, length).forEach { to.trySendBlocking(TurnEvent.Framed(it)) }
        }
    }

    private fun refusal(response: Response): TurnEvent {
        val why = errorOf(response.body.string())
        return TurnEvent.Refused(response.code, why?.let { ChatProblem.Said(it.message, it.code) })
    }

    private companion object {
        const val CHUNK = 8 * 1024
    }
}
