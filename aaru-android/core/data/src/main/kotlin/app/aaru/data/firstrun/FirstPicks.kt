package app.aaru.data.firstrun

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.AddLibraryItem
import app.aaru.api.generated.models.DiscoverRow
import app.aaru.api.generated.models.DiscoverRowKind
import app.aaru.api.generated.models.FavoriteKind
import app.aaru.api.generated.models.Favorites
import app.aaru.api.generated.models.FavoritesUpdate
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.OnboardingPicked
import app.aaru.api.generated.models.OnboardingPicks
import app.aaru.api.generated.models.OnboardingRelatedItem
import app.aaru.api.generated.models.OnboardingRelatedRequest
import app.aaru.api.generated.models.TitleSummary
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.di.ApplicationScope
import app.aaru.data.library.ShelfWrites
import app.aaru.data.library.SyncedShelf
import app.aaru.data.lists.ref
import app.aaru.rules.MediaKind
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The most favorites a kind holds (FAV-001). */
public const val MOST_FAVORITES: Int = 10

/** What a first run asks for and saves. */
public interface FirstPicks {
    /** Well-known titles of a kind, the same for everyone. */
    public suspend fun rows(kind: MediaKind): CallResult<List<DiscoverRow>>

    /** Adds them as one action, 60 at most. A title that is in the library already stays as it is. */
    public suspend fun add(picks: List<AddLibraryItem>): CallResult<OnboardingPicked>

    /** Titles the catalog knows to be related to [titles], 30 at most: never a recommendation. */
    public suspend fun related(titles: List<UUID>): CallResult<List<OnboardingRelatedItem>>

    /** Puts [titles] after the favorites the kind has, as far as there is room. */
    public suspend fun star(kind: MediaKind, titles: List<MediaRef>): CallResult<Unit>
}

internal class PicksRepository @Inject constructor(
    private val api: DefaultApi,
    private val shelf: SyncedShelf,
    private val writes: ShelfWrites,
    @param:ApplicationScope private val scope: CoroutineScope
) : FirstPicks {
    override suspend fun rows(kind: MediaKind): CallResult<List<DiscoverRow>> =
        call({ api.getOnboardingRows(kind.row) }) { answer -> answer.body()?.rows?.filter { it.items.isNotEmpty() } }

    override suspend fun add(picks: List<AddLibraryItem>): CallResult<OnboardingPicked> = writes.outlivingTheScreen {
        call({ api.addOnboardingPicks(OnboardingPicks(picks)) }) { it.body() }.also {
            // The answer names the new items only by id. Nobody waits for them.
            if (it is CallResult.Done) scope.launch { shelf.sync() }
        }
    }

    override suspend fun related(titles: List<UUID>): CallResult<List<OnboardingRelatedItem>> =
        call({ api.getOnboardingRelated(OnboardingRelatedRequest(titles)) }) { it.body()?.items }

    override suspend fun star(kind: MediaKind, titles: List<MediaRef>): CallResult<Unit> = writes.outlivingTheScreen {
        when (val read = call({ api.getMyFavorites() }) { it.body() }) {
            is CallResult.Failure -> read

            is CallResult.Done -> {
                val there = read.value.of(kind).map(TitleSummary::ref)
                val all = (there + titles).distinctBy(MediaRef::titleId)
                if (all.size == there.size) {
                    CallResult.Done(Unit)
                } else {
                    call({ api.setMyFavorites(kind.favorite, FavoritesUpdate(all.take(MOST_FAVORITES))) }) { }
                }
            }
        }
    }
}

private fun Favorites.of(kind: MediaKind): List<TitleSummary> = when (kind) {
    MediaKind.Film -> film
    MediaKind.Show -> show
    MediaKind.Anime -> anime
    MediaKind.Manga -> manga
    MediaKind.Book -> book
    MediaKind.Music -> album
}

private val MediaKind.row: DiscoverRowKind
    get() = when (this) {
        MediaKind.Film -> DiscoverRowKind.film
        MediaKind.Show -> DiscoverRowKind.show
        MediaKind.Anime -> DiscoverRowKind.anime
        MediaKind.Manga -> DiscoverRowKind.manga
        MediaKind.Book -> DiscoverRowKind.book
        MediaKind.Music -> DiscoverRowKind.album
    }

private val MediaKind.favorite: FavoriteKind
    get() = when (this) {
        MediaKind.Film -> FavoriteKind.film
        MediaKind.Show -> FavoriteKind.show
        MediaKind.Anime -> FavoriteKind.anime
        MediaKind.Manga -> FavoriteKind.manga
        MediaKind.Book -> FavoriteKind.book
        MediaKind.Music -> FavoriteKind.album
    }
