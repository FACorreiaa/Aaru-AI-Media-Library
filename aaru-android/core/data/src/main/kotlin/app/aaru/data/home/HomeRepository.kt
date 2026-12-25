package app.aaru.data.home

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.ContinueEntry
import app.aaru.api.generated.models.TonightFeedback
import app.aaru.api.generated.models.TonightFeedback.Verdict
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.library.ShelfWrites
import app.aaru.data.title.TitlePages
import app.aaru.data.title.TitleWrite
import app.aaru.data.title.Written
import app.aaru.rules.episode
import app.aaru.rules.key
import app.aaru.rules.ticked
import java.time.Clock
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/** Home's writes, over what [HomeFeed] reads. */
internal class HomeRepository @Inject constructor(
    private val feed: HomeFeed,
    private val api: DefaultApi,
    private val titles: TitlePages,
    private val writes: ShelfWrites,
    private val clock: Clock
) : Home {
    override val parts: StateFlow<HomeParts> get() = feed.parts

    override suspend fun refresh(asked: Boolean) = feed.refresh(asked)

    override suspend fun tick(card: ContinueEntry): CallResult<Written> = writes.outlivingTheScreen {
        val home = feed.writer()
        val moved = card.ticked()
        var place = 0
        home.put { parts ->
            parts.continuing { cards ->
                place = cards.indexOfFirst { it.libraryItemId == card.libraryItemId }
                cards.mapNotNull { if (it.libraryItemId == card.libraryItemId) moved else it }
            }
        }
        val result = titles.write(card.libraryItemId, TitleWrite.Tick(card.next, watched = true))
        if (result is CallResult.Failure && place >= 0) {
            home.put { parts ->
                parts.continuing { cards ->
                    // Unless Home was read again meanwhile, which knows better.
                    val now = cards.find { it.libraryItemId == card.libraryItemId }
                    val others = cards - setOfNotNull(now)
                    if (now == moved) others.take(place) + card + others.drop(place) else cards
                }
            }
        }
        result
    }

    override suspend fun markSeason(card: ContinueEntry): CallResult<Written> =
        titles.write(card.libraryItemId, TitleWrite.Season(card.next.season))

    override suspend fun mark(entry: CalendarEntry, watched: Boolean): CallResult<Written> = writes.outlivingTheScreen {
        val home = feed.writer()
        fun show(watched: Boolean) = home.put { parts ->
            parts.copy(airing = parts.airing?.map { if (it.key == entry.key) it.copy(watched = watched) else it })
        }
        show(watched)
        val result = titles.write(entry.libraryItemId, TitleWrite.Tick(entry.episode, watched))
        if (result is CallResult.Failure) show(!watched)
        result
    }

    override suspend fun setAside(item: UUID, verdict: Verdict): CallResult<Unit> = writes.outlivingTheScreen {
        val home = feed.writer()
        home.put { it.copy(hidden = it.hidden + item) }
        val result = call({ api.sendTonightFeedback(item, TonightFeedback(verdict), clock.zone.id) }) { }
        if (result is CallResult.Done) home.askTonight() else home.put { it.copy(hidden = it.hidden - item) }
        result
    }

    private fun HomeParts.continuing(change: (List<ContinueEntry>) -> List<ContinueEntry>): HomeParts =
        copy(upNext = upNext?.let { it.copy(continueWatching = change(it.continueWatching)) })
}
