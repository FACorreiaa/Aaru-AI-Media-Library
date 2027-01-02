package app.aaru.api

import app.aaru.api.generated.models.ChatAttachment
import java.io.IOException
import java.util.UUID
import kotlinx.serialization.SerializationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** A chat's route whose body is the file itself. The generated client would send its path as JSON. */
public interface ChatUploads {
    @POST("v1/chats/{id}/attachments")
    public suspend fun attach(
        @Path("id") chat: UUID,
        @Query("filename") name: String?,
        @Body file: RequestBody
    ): Response<ChatAttachment>
}

public sealed interface ChatAttached {
    /** [file] is what the server read it as, and [chat] the one it is in. */
    public data class Done(val chat: UUID, val file: ChatAttachment) : ChatAttached

    public data class Refused(val problem: ChatProblem) : ChatAttached
}

/** Files in the [thread]'s chat, for its next question (ASK-010). The first one starts the chat if there is none. */
public class ChatAttachments(private val thread: ChatThread, private val uploads: ChatUploads) {
    /** What is in [file] is the server's to say. [name] is null for pasted text. */
    public suspend fun attach(file: ByteArray, name: String?): ChatAttached = when (val to = thread.chatFor()) {
        is Destination.Chat -> send(to.id, file, name)
        is Destination.Nowhere -> ChatAttached.Refused(to.reply.problem ?: ChatProblem.Unreachable)
    }

    private suspend fun send(chat: UUID, file: ByteArray, name: String?): ChatAttached = try {
        val answer = uploads.attach(chat, name, file.toRequestBody(BYTES))
        val why = answer.errorBody()?.string()?.let(::errorOf)
        answer.body()?.let { ChatAttached.Done(chat, it) }
            ?: ChatAttached.Refused(why?.let { ChatProblem.Said(it.message, it.code) } ?: ChatProblem.Unreachable)
    } catch (_: IOException) {
        ChatAttached.Refused(ChatProblem.Unreachable)
    } catch (_: SerializationException) {
        ChatAttached.Refused(ChatProblem.Unreachable)
    }

    /** One that stays is gone within the hour anyway. */
    public suspend fun detach(from: ChatAttached.Done) {
        try {
            thread.api.deleteChatAttachment(from.chat, from.file.id)
        } catch (_: IOException) {
            return
        }
    }

    private companion object {
        val BYTES = "application/octet-stream".toMediaType()
    }
}
