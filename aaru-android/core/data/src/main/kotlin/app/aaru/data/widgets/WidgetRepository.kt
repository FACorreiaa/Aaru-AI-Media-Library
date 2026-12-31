package app.aaru.data.widgets

import app.aaru.api.generated.models.EpisodeRef
import app.aaru.data.CallResult
import app.aaru.data.home.Home
import app.aaru.data.home.HomeFeed
import app.aaru.data.home.HomeParts
import app.aaru.data.library.Shelf
import app.aaru.data.library.SyncedShelf
import app.aaru.data.session.SessionManager
import app.aaru.data.session.SessionState
import app.aaru.rules.NowGroup
import app.aaru.rules.nowTitles
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

@Singleton
internal class WidgetRepository @Inject constructor(
    private val session: SessionManager,
    private val feed: HomeFeed,
    private val home: Home,
    private val shelf: SyncedShelf
) : Widgets {
    /** The changes to the shelf that what was read last already has. */
    @Volatile
    private var upTo = 0

    override val snapshots: Flow<WidgetSnapshot?> = flow {
        if (signedIn()) loaded()
        emitAll(
            combine(session.state, feed.parts, shelf.shelf) { state, parts, shelf ->
                if (state == SessionState.SignedIn) snapshot(parts, shelf) else null
            }
        )
    }.distinctUntilChanged()

    private fun snapshot(parts: HomeParts, shelf: Shelf): WidgetSnapshot? {
        val upNext = parts.upNext
        val airing = parts.airing
        if (upNext == null || airing == null) return null
        val listening = nowTitles(shelf.entries).find { it.group == NowGroup.Listening }?.active.orEmpty()
        return WidgetSnapshot(upNext.continueWatching, airing, listening.map { it.entry }, parts.streak)
    }

    /** Once it is known. The token is there from then on. */
    private suspend fun signedIn() = session.state.first { it != SessionState.Loading } == SessionState.SignedIn

    private suspend fun loaded() {
        feed.loading.join()
        shelf.loading.join()
    }

    override suspend fun refresh() {
        if (!signedIn()) return
        shelf.sync()
        read()
    }

    private suspend fun read() {
        upTo = shelf.shelf.value.changes
        feed.writer().askWidgets()
    }

    override suspend fun follow(wanted: () -> Boolean) {
        shelf.shelf.map { it.changes }.distinctUntilChanged().collectLatest { changes ->
            // A run of ticks is read once, when it is over.
            delay(SETTLED)
            if (changes != upTo && wanted() && signedIn()) read()
        }
    }

    override suspend fun markWatched(item: UUID, episode: EpisodeRef): Boolean {
        if (!signedIn()) return false
        loaded()
        val cards = feed.parts.value.upNext?.continueWatching.orEmpty()
        val card = cards.find { it.libraryItemId == item && it.next == episode }
        val saved = card == null || home.tick(card) is CallResult.Done
        // What really comes next, how much is left and whether that is a finale.
        if (saved && card != null) read()
        return saved
    }

    private companion object {
        val SETTLED = 2.seconds
    }
}
