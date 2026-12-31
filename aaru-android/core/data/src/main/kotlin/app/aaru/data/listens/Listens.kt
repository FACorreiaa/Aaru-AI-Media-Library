package app.aaru.data.listens

import app.aaru.api.generated.models.ListenPage
import app.aaru.api.generated.models.ListenTopItemsInner
import app.aaru.data.CallResult
import app.aaru.rules.ListenRank
import app.aaru.rules.ListenSpan
import java.time.OffsetDateTime

/** What the user played, as music scrobblers sent it (MUS-005). A log: it never changes the library. */
public interface Listens {
    /** The newest, or those that started [before] a time: the page before's `next`. */
    public suspend fun recent(before: OffsetDateTime? = null): CallResult<ListenPage>

    /** The most played over [span], whose days are the user's own. */
    public suspend fun top(rank: ListenRank, span: ListenSpan): CallResult<List<ListenTopItemsInner>>
}
