package app.aaru.feature.sports

import app.aaru.data.CallResult
import app.aaru.rules.SportsPace
import app.aaru.rules.SportsSeen
import kotlinx.coroutines.delay

/**
 * One thing read from the server, over and over while it changes.
 *
 * @property value the last one that came.
 * @property problem why the one asked for last did not. [value] is then from before.
 */
internal data class Answer<out T : Any>(
    val value: T? = null,
    val loading: Boolean = true,
    val problem: CallResult.Failure? = null
)

internal fun <T : Any> Answer<T>.with(result: CallResult<T>): Answer<T> = when (result) {
    is CallResult.Done -> Answer(result.value, loading = false)
    is CallResult.Failure -> copy(loading = false, problem = result)
}

/** Reads, and again for as long as that changes anything. [read] says what it saw, or null when nothing came. */
internal suspend fun keepReading(read: suspend () -> SportsSeen?) {
    val pace = SportsPace()
    while (true) {
        delay(pace.next(read()) ?: return)
    }
}
