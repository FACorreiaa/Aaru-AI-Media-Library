package app.aaru.data.history

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.Action
import app.aaru.data.CallResult
import app.aaru.data.call
import javax.inject.Inject

/** Every library write, whoever made it: a tap, an import, a connected app or Aaru. */
public interface Journal {
    /** Newest first, as many as the server gives at once. An undo is an action of its own. */
    public suspend fun actions(): CallResult<List<Action>>
}

internal class JournalRepository @Inject constructor(private val api: DefaultApi) : Journal {
    override suspend fun actions(): CallResult<List<Action>> = call({ api.listActions(MOST) }) { it.body()?.items }

    private companion object {
        /** `Limit` in `openapi.yaml`. */
        const val MOST = 200
    }
}
