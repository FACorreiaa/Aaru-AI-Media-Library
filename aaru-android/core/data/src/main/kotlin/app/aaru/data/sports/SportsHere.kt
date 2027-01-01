package app.aaru.data.sports

import app.aaru.api.generated.models.SportSettings
import app.aaru.data.CallResult
import kotlinx.coroutines.flow.StateFlow

/** Whether this server has Sports at all, and the country to watch in (SPT-005). */
public interface SportsHere {
    /** Null until the server has said. */
    public val setting: StateFlow<SportSettings?>

    /** Reads [setting] again. What was known stays when that fails. */
    public suspend fun look(): CallResult<Unit>

    /** Keeps [country], an ISO 3166-1 alpha-2 code, as the one whose channels come first. Null forgets it. */
    public suspend fun watchIn(country: String?): CallResult<Unit>
}
