package app.aaru.data

import app.aaru.api.AaruJson
import app.aaru.api.generated.models.ErrorResponse
import java.io.IOException
import kotlinx.serialization.SerializationException
import retrofit2.Response

/** What came of a call the user is waiting on. */
public sealed interface CallResult<out T> {
    public data class Done<T>(val value: T) : CallResult<T>

    /** Why it did not happen. */
    public sealed interface Failure : CallResult<Nothing>

    /** The server said no, in words meant for the user, or null when its answer could not be read. */
    public data class Refused(val message: String?) : Failure

    /** The server was not reached. */
    public data object Offline : Failure
}

/** Makes [request] and sorts its outcome. [value] reads the answer; null means it was not usable. */
internal suspend fun <R, T : Any> call(request: suspend () -> Response<R>, value: (Response<R>) -> T?): CallResult<T> =
    call(request, refused = { null }, value)

/** The same, with [refused] making an answer of a refusal the app has its own way on from. */
internal suspend fun <R, T : Any> call(
    request: suspend () -> Response<R>,
    refused: (ErrorResponse) -> T?,
    value: (Response<R>) -> T?
): CallResult<T> = try {
    val response = request()
    if (response.isSuccessful) {
        value(response)?.let { CallResult.Done(it) } ?: CallResult.Refused(null)
    } else {
        val why = response.errorBody()?.string()?.let(::errorOf)
        why?.let(refused)?.let { CallResult.Done(it) } ?: CallResult.Refused(why?.message)
    }
} catch (_: IOException) {
    CallResult.Offline
} catch (_: SerializationException) {
    CallResult.Refused(null)
}

/** A proxy in between answers in HTML, which is not for the user. */
private fun errorOf(body: String): ErrorResponse? = try {
    AaruJson.decodeFromString<ErrorResponse>(body)
} catch (_: SerializationException) {
    null
}
