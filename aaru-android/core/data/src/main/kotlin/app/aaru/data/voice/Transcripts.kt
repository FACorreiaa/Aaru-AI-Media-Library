package app.aaru.data.voice

import app.aaru.api.VoiceUploads
import app.aaru.api.errorOf
import app.aaru.data.CallResult
import app.aaru.data.firstrun.AiSharing
import java.io.IOException
import java.net.HttpURLConnection.HTTP_ENTITY_TOO_LARGE
import java.net.HttpURLConnection.HTTP_UNAVAILABLE
import javax.inject.Inject
import kotlinx.serialization.SerializationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

/** What came of a recording: its words and the language Whisper heard, or why there are none. */
internal sealed interface Heard {
    data class Words(val text: String, val language: String) : Heard

    data class Nothing(val why: VoiceProblem) : Heard
}

/** Turns a recording into words on Aaru's own server, which keeps neither. */
internal class Transcripts @Inject constructor(private val uploads: VoiceUploads, private val sharing: AiSharing) {
    suspend fun of(recording: VoiceRecording): Heard = try {
        val answer = uploads.transcribe(recording.audio.toRequestBody(M4A), recording.seconds)
        val words = answer.body()
        if (words != null) {
            Heard.Words(words.text, words.language)
        } else {
            Heard.Nothing(refusal(answer.code(), answer.errorBody()?.string().orEmpty()))
        }
    } catch (_: IOException) {
        Heard.Nothing(VoiceProblem.Failed(CallResult.Offline))
    } catch (_: SerializationException) {
        Heard.Nothing(VoiceProblem.Failed(CallResult.Refused(null)))
    }

    private fun refusal(status: Int, body: String): VoiceProblem = when (status) {
        UNPROCESSABLE -> VoiceProblem.NotHeard

        HTTP_ENTITY_TOO_LARGE -> VoiceProblem.TooLong

        TOO_MANY -> VoiceProblem.TooMany

        HTTP_UNAVAILABLE -> VoiceProblem.Off

        else -> {
            val why = errorOf(body)
            if (why?.code == SHARING_NEEDED) sharing.refused()
            VoiceProblem.Failed(CallResult.Refused(why?.message))
        }
    }

    private companion object {
        val M4A = "audio/mp4".toMediaType()
        const val UNPROCESSABLE = 422
        const val TOO_MANY = 429
        const val SHARING_NEEDED = "ai_sharing_required"
    }
}
