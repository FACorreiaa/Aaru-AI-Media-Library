package app.aaru.data.listens

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.DefaultApi.ByGetTopListens
import app.aaru.api.generated.DefaultApi.SpanGetTopListens
import app.aaru.api.generated.models.ListenPage
import app.aaru.api.generated.models.ListenTopItemsInner
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.rules.ListenRank
import app.aaru.rules.ListenSpan
import java.time.Clock
import java.time.LocalDate
import java.time.OffsetDateTime
import javax.inject.Inject

internal class ListenRepository @Inject constructor(private val api: DefaultApi, private val clock: Clock) : Listens {
    override suspend fun recent(before: OffsetDateTime?): CallResult<ListenPage> =
        call({ api.listListens(before, PAGE) }) { it.body() }

    override suspend fun top(rank: ListenRank, span: ListenSpan): CallResult<List<ListenTopItemsInner>> = call({
        api.getTopListens(
            by = when (rank) {
                ListenRank.Artists -> ByGetTopListens.artist
                ListenRank.Tracks -> ByGetTopListens.track
                ListenRank.Albums -> ByGetTopListens.album
            },
            // The server knows a calendar year by its number, and the others by their name.
            year = LocalDate.now(clock).year.takeIf { span == ListenSpan.Year },
            span = when (span) {
                ListenSpan.Week -> SpanGetTopListens.last7
                ListenSpan.Month -> SpanGetTopListens.last30
                ListenSpan.Year -> null
                ListenSpan.All -> SpanGetTopListens.all
            },
            tz = clock.zone.id,
            limit = TOP
        )
    }) { it.body()?.items }

    private companion object {
        const val PAGE = 50
        const val TOP = 20
    }
}
