package app.aaru.data.session

import kotlin.coroutines.cancellation.CancellationException

/**
 * What [work] gives, or null when it fails in any way. For work whose failure has one answer, such
 * as "there is no session": some phones' Keystores throw errors no signature names, and one of
 * them must not stop the app from opening.
 */
@Suppress("TooGenericExceptionCaught")
internal suspend fun <T> attempt(work: suspend () -> T): T? = try {
    work()
} catch (stopped: CancellationException) {
    throw stopped
} catch (_: Exception) {
    null
}
