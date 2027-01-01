package app.aaru.api

import app.aaru.api.generated.models.ErrorResponse
import kotlinx.serialization.SerializationException

/** The server's refusal in [body], or null: a proxy in between answers in HTML, which is not for the user. */
public fun errorOf(body: String): ErrorResponse? = try {
    AaruJson.decodeFromString<ErrorResponse>(body)
} catch (_: SerializationException) {
    null
}
