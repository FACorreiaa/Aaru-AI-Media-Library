package app.aaru.data.firstrun

import app.aaru.api.generated.models.AISharing
import app.aaru.data.CallResult
import kotlinx.coroutines.flow.StateFlow

/** Whether the account still has its first run to do (ONB-001). */
public enum class FirstRunStands {
    /** Nothing is shown yet, for a few seconds at most. */
    Checking,
    Pending,
    Done
}

/** What the app has to know of the signed-in account. [sharing] is null until the server has said. */
public data class Standing(val firstRun: FirstRunStands = FirstRunStands.Checking, val sharing: AISharing.State? = null)

/** The once-only flow a new account sees before Home. */
public interface FirstRun {
    public val standing: StateFlow<Standing>

    /**
     * Finds out, once a session. It never keeps the user out: a check that fails or takes too long
     * opens the app, and is made again at the next launch.
     */
    public fun check()

    /**
     * Something the user opened goes first: the app opens without its first run. The server is not told, so
     * the next launch shows it again.
     */
    public fun putOff()

    /** The flow is over, finished or [skipped], and the app opens. The server is told, and not waited for. */
    public fun finish(skipped: Boolean)
}

/** The user's yes or no to Aaru sending their data to its AI provider (PRV-002). The server holds the rule. */
public interface AiSharing {
    public val standing: StateFlow<Standing>

    /** Reads the answer again: it may have changed on another device. A failure keeps the last one known. */
    public suspend fun look(): CallResult<Unit>

    /** A [CallResult.Failure] leaves the answer as it was. */
    public suspend fun answer(allowed: Boolean): CallResult<Unit>

    /** The server would not send something to the provider: the answer changed elsewhere, and is asked for again. */
    public fun refused()
}
