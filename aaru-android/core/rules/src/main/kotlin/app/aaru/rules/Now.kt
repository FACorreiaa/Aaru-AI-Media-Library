package app.aaru.rules

import app.aaru.api.generated.models.BookProgress
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MangaProgress
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.ShowProgress
import java.math.RoundingMode
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID

/** How far along a title is, as facts: the app words them. */
public sealed interface Position {
    /** 0 to 1, when the share done is known. */
    public val done: Float?

    public data class Episodes(val watched: Int, val aired: Int) : Position {
        override val done: Float get() = share(watched, aired)
    }

    /** Where a manga reader is: a chapter, a volume or both. */
    public data class Chapters(val chapter: Int?, val chapters: Int?, val volume: Int?) : Position {
        override val done: Float? get() = if (chapter == null || chapters == null) null else share(chapter, chapters)
    }

    public data class Page(val page: Int, val pages: Int?) : Position {
        override val done: Float? get() = pages?.let { share(page, it) }
    }

    public data class Percent(val percent: Int) : Position {
        override val done: Float get() = share(percent, WHOLE)
    }

    public companion object {
        private const val WHOLE = 100

        private fun share(part: Int, whole: Int): Float = if (whole <=
            0
        ) {
            0f
        } else {
            (part.toFloat() / whole).coerceIn(0f, 1f)
        }

        /** Null before the user has logged any. */
        internal fun of(
            show: ShowProgress?,
            book: BookProgress?,
            manga: MangaProgress?,
            pages: Int?,
            chapters: Int?
        ): Position? {
            val percent = book?.percent
            val page = book?.page
            return when {
                show != null && show.airedCount > 0 -> Episodes(show.watchedCount, show.airedCount)
                manga?.chapter != null || manga?.volume != null -> Chapters(manga.chapter, chapters, manga.volume)
                percent != null -> Percent(percent.setScale(0, RoundingMode.HALF_UP).toInt())
                page != null -> Page(page, pages)
                else -> null
            }
        }
    }
}

/** How far the first watch or read is. */
public val LibraryEntry.position: Position?
    get() = Position.of(progress, bookProgress, mangaProgress, title.pageCount, title.chapterCount)

/** The one next step a Now card offers. */
public sealed interface NowStep {
    public data class Tick(val episode: EpisodeRef) : NowStep

    public data class Chapter(val number: Int) : NowStep

    /** The page is asked for first. */
    public data object Page : NowStep

    public data object Finish : NowStep
}

/**
 * One card in "Now" (APP-017). An open rewatch or reread (LIB-008) is read from its run, never from
 * the first watch, and [run] is where its writes go.
 */
public data class NowItem(val entry: LibraryEntry, val kind: MediaKind) {
    private val active = entry.activeRun

    public val run: UUID? get() = active?.id

    public val position: Position? = if (active == null) {
        entry.position
    } else {
        Position.of(
            active.progress,
            active.bookProgress,
            active.mangaProgress,
            entry.title.pageCount,
            entry.title.chapterCount
        )
    }

    /** The next episode to tick, for shows and anime. */
    public val next: EpisodeRef? get() = (if (active == null) entry.progress else active.progress)?.nextEpisode

    /** The page the user is on, to start editing from. */
    public val page: Int? get() = (if (active == null) entry.bookProgress else active.bookProgress)?.page

    /** What the card offers, the first being the main one. */
    public val steps: List<NowStep>
        get() {
            val episode = next
            val chapter = (if (active == null) entry.mangaProgress else active.mangaProgress)?.chapter ?: 0
            return when {
                episode != null -> listOf(NowStep.Tick(episode))
                kind == MediaKind.Book -> listOf(NowStep.Page, NowStep.Finish)
                kind == MediaKind.Manga -> listOf(NowStep.Chapter(chapter + 1), NowStep.Finish)
                else -> listOf(NowStep.Finish)
            }
        }
}

/** Now's groups, and the page "Show all" opens for each (APP-018). */
public enum class NowGroup(public val kinds: List<MediaKind>) {
    Watching(listOf(MediaKind.Film, MediaKind.Show, MediaKind.Anime)),
    Reading(listOf(MediaKind.Book, MediaKind.Manga)),
    Listening(listOf(MediaKind.Music))
}

public enum class NowSort { Recent, AirsNext, Title }

/** One group's titles: what the user keeps up with, and apart from it the anime backlog. */
public data class NowTitles(val group: NowGroup, val active: List<NowItem>, val backlog: List<NowItem>)

/** When the user last moved it: their newest tick in Aaru, else the item's last change. */
private val LibraryEntry.recentAt: OffsetDateTime get() = lastWatchedAt ?: updatedAt

/**
 * Titles in progress and open rewatches, newest activity first, in the groups that hold any. A chosen
 * [kind] keeps only that kind. Anime the user never touched in Aaru (the server's `inBacklog`) is told
 * apart from the rest.
 */
public fun nowTitles(entries: Collection<LibraryEntry>, kind: MediaKind? = null): List<NowTitles> {
    val items = entries
        .filter { it.status == LibraryStatus.inProgress || it.activeRun != null }
        .sortedByDescending { it.recentAt }
        .mapNotNull { entry -> entry.title.kind?.let { NowItem(entry, it) } }
        .filter { kind == null || it.kind == kind }
    return NowGroup.entries.mapNotNull { group ->
        val (backlog, active) = items.filter { it.kind in group.kinds }.partition { it.entry.inBacklog }
        if (backlog.isEmpty() && active.isEmpty()) null else NowTitles(group, active, backlog)
    }
}

/** [airings]: when each show airs next, by library item id. A title with none keeps its place after those. */
public fun List<NowItem>.sortedFor(sort: NowSort, airings: Map<UUID, OffsetDateTime> = emptyMap()): List<NowItem> =
    when (sort) {
        NowSort.Recent -> this
        NowSort.Title -> sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.entry.title.title })
        NowSort.AirsNext -> sortedBy { airings[it.entry.id]?.toInstant() ?: Instant.MAX }
    }

/** Whether "Mark watched" has anything to do. Books, manga and albums have their own words and are not offered it. */
public val LibraryEntry.canMarkWatched: Boolean
    get() = when {
        status == LibraryStatus.finished -> false
        title.type == MediaType.movie -> true
        title.type == MediaType.show -> progress?.let { it.watchedCount < it.airedCount } ?: true
        else -> false
    }
