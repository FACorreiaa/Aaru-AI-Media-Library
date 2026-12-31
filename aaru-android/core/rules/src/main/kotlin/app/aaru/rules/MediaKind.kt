package app.aaru.rules

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.TitleSummary
import java.util.UUID

/**
 * How the library is browsed, in its order: anime is its own shelf even though it is a show or a
 * film. Music is albums, manga is AniList's MANGA type.
 */
public enum class MediaKind {
    Film,
    Show,
    Anime,
    Manga,
    Book,
    Music;

    public companion object {
        /** Null for a type added after this app was built, which has no shelf here. */
        public fun of(type: MediaType, isAnime: Boolean): MediaKind? = when (type) {
            MediaType.book -> Book
            MediaType.album -> Music
            MediaType.manga -> Manga
            MediaType.movie -> if (isAnime) Anime else Film
            MediaType.show -> if (isAnime) Anime else Show
            MediaType.unknown -> null
        }
    }
}

public val TitleSummary.kind: MediaKind? get() = MediaKind.of(type, isAnime)

public val CatalogHit.kind: MediaKind? get() = MediaKind.of(type, isAnime)

/** The statuses a title can be added with: every one but dropped. */
public val addableStatuses: List<LibraryStatus> =
    listOf(LibraryStatus.wishlist, LibraryStatus.inProgress, LibraryStatus.onHold, LibraryStatus.finished)

/** Library's status tabs (LIB-007): what the user is in the middle of first. */
public val statusTabs: List<LibraryStatus> = listOf(
    LibraryStatus.inProgress,
    LibraryStatus.wishlist,
    LibraryStatus.onHold,
    LibraryStatus.finished,
    LibraryStatus.dropped
)

/** The provider ids that identify one title, for "In your library" on a search result. */
public val ExternalIds.keys: Set<String>
    get() = listOf(
        "tmdb" to tmdb,
        "imdb" to imdb,
        "isbn" to isbn,
        "openLibrary" to openLibrary,
        "anilist" to anilist,
        "mal" to mal,
        "trakt" to trakt,
        "tvdb" to tvdb,
        "musicbrainz" to musicbrainz
    ).mapNotNullTo(mutableSetOf()) { (provider, id) -> id?.let { "$provider:$it" } }

/** A provider id when there is one, so the same title from two searches is one result. */
public val CatalogHit.key: String get() = "$type:" + (ids.keys.minOrNull() ?: "$title-${year ?: 0}")

/** Finds the library's own item for a search result: the same type, and any provider id in common. */
public class LibraryIndex(entries: Collection<LibraryEntry>) {
    private val items = buildMap {
        for (entry in entries) entry.title.ids.keys.forEach { put(entry.title.type to it, entry.id) }
    }

    public fun find(hit: CatalogHit): UUID? = find(hit.type, hit.ids)

    /** The same, for a title something else points at, as a listen does at its album. */
    public fun find(ref: MediaRef): UUID? = ref.ids?.let { find(ref.type, it) }

    private fun find(type: MediaType, ids: ExternalIds): UUID? = ids.keys.firstNotNullOfOrNull { items[type to it] }
}
