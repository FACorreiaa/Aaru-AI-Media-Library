package app.aaru.api

import app.aaru.api.generated.models.ChatTranscript
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/** A spoken question as it was recorded. The generated client would send the file's path as JSON. */
public interface VoiceUploads {
    /** [seconds] is how long it is; the server takes 60 at most. */
    @POST("v1/chats/transcribe")
    public suspend fun transcribe(
        @Body audio: RequestBody,
        @Header("X-Audio-Seconds") seconds: Double
    ): Response<ChatTranscript>
}
