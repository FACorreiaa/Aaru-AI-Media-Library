package app.aaru.feature.title

import app.aaru.api.generated.models.Episode
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryRun
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.Season
import app.aaru.api.generated.models.TitleDetail
import app.aaru.api.generated.models.TitleTree
import app.aaru.api.generated.models.TitleWatch
import app.aaru.api.generated.models.World
import app.aaru.data.CallResult
import app.aaru.data.title.TitleWrite
import app.aaru.rules.CaughtUp
import app.aaru.rules.MediaKind
import app.aaru.rules.aired
import app.aaru.rules.caughtUp
import app.aaru.rules.hasAired
import app.aaru.rules.isSpecials
import app.aaru.rules.kind
import app.aaru.rules.orderedSeasons
import app.aaru.rules.ref
import java.math.BigDecimal
import java.time.Instant
import java.time.ZonedDateTime
import java.util.UUID

internal sealed interface TitleContent {
    data object Loading : TitleContent

    /** Not in the library: removed on another device, or its add undone in History. */
    data object Gone : TitleContent

    /** It never loaded here. */
    data class Missing(val why: CallResult.Failure) : TitleContent

    /**
     * The title's page (DESIGN.md §4).
     *
     * @property entry the library item, with what is on its way to the server already in it.
     * @property title the catalog's part, null until it has loaded. [failed] is why it, or the ticks, did not.
     * @property ticksKnown the item came with its ticks, which the library's shelf leaves out.
     * @property behind why the item may be out of date.
     * @property showsFirst during a rewatch, the first watch's ticks are on screen.
     * @property related the titles one relation away, null while there is nothing to say of them.
     * @property tree where it leads, null when nowhere or not known.
     * @property world the larger story it is part of, null when there is none or not yet.
     */
    data class Room(
        val entry: LibraryEntry,
        val kind: MediaKind,
        val now: ZonedDateTime,
        val title: TitleDetail? = null,
        val failed: CallResult.Failure? = null,
        val ticksKnown: Boolean = true,
        val behind: CallResult.Failure? = null,
        val sending: List<TitleWrite> = emptyList(),
        val showsFirst: Boolean = false,
        val places: TitleWatch? = null,
        val related: Related? = null,
        val tree: TitleTree? = null,
        val world: World? = null
    ) : TitleContent {
        private val instant: Instant get() = now.toInstant()
        val isShow: Boolean get() = entry.title.type == MediaType.show
        val isRead: Boolean get() = kind == MediaKind.Book || kind == MediaKind.Manga

        /** The open rewatch the ticks are for, or null when they are the first watch's. */
        val run: UUID? get() = entry.activeRun?.id?.takeIf { isShow && !showsFirst }

        /** The ticks on screen: the open rewatch's, or the first watch's. */
        val watched: Set<EpisodeRef> = (if (run == null) entry.watchedEpisodes else openRun?.watchedEpisodes)
            .orEmpty()
            .toSet()
        private val openRun: LibraryRun? get() = entry.runs?.find { it.id == entry.activeRun?.id }

        /** The server's own next, so this page and the library's card name the same one. */
        val next: EpisodeRef?
            get() = (if (run == null) entry.progress else entry.activeRun?.progress)?.nextEpisode

        /** Null while there is nothing to tick yet. */
        val seasons: List<Season>? get() = title?.takeIf { ticksKnown }?.orderedSeasons
        val caughtUp: CaughtUp? get() = if (isShow) caughtUp(entry, title, instant) else null
        val pastRuns: List<LibraryRun> get() = entry.runs.orEmpty().filter { it.finishedAt != null }

        /** A rewatch is being started, moved or ended. Its buttons wait. */
        val runBusy: Boolean
            get() = sending.any {
                it is TitleWrite.StartRun || it is TitleWrite.Run || it is TitleWrite.DeleteRun || it is TitleWrite.Show
            }

        fun hasAired(episode: Episode): Boolean = title?.hasAired(episode, instant) == true

        /** What has not aired cannot be ticked, but a tick already there can be taken off. */
        fun canTick(episode: Episode): Boolean = hasAired(episode) || episode.ref in watched

        /** Aired and not yet ticked. Specials are ticked one at a time. */
        fun left(season: Season): Set<EpisodeRef> =
            if (season.isSpecials) emptySet() else title?.aired(season, instant).orEmpty() - watched

        fun isTicking(episode: EpisodeRef): Boolean = sending.any {
            when (it) {
                is TitleWrite.Tick -> it.episode == episode
                is TitleWrite.Season -> it.number == episode.season
                is TitleWrite.Show -> true
                else -> false
            }
        }
    }
}

/** A write on its way. A class of its own, so two alike are still two. */
internal class Sending(val write: TitleWrite)

/** What the page holds beside the library's shelf. */
internal data class Held(
    val entry: LibraryEntry? = null,
    val title: TitleDetail? = null,
    val loading: Boolean = true,
    val entryProblem: CallResult.Failure? = null,
    val titleProblem: CallResult.Failure? = null,
    /** The server no longer has the item. */
    val gone: Boolean = false,
    val places: TitleWatch? = null,
    val sending: List<Sending> = emptyList(),
    /** How many writes have been answered. */
    val sent: Int = 0,
    /** Let go of on the slider and not sent yet. */
    val rating: BigDecimal? = null,
    val showsFirst: Boolean = false
) {
    /** An answer older than what is held changes nothing. */
    fun with(entry: LibraryEntry): Held {
        val older = this.entry?.let { entry.updatedAt.isBefore(it.updatedAt) } == true
        // With no rewatch open the page is about the first watch again.
        return if (older) this else copy(entry = entry, showsFirst = showsFirst && entry.activeRun != null)
    }
}

internal fun titleContent(onShelf: LibraryEntry?, held: Held, now: ZonedDateTime): TitleContent {
    val saved = newest(onShelf, held.entry).takeUnless { held.gone }
    val kind = saved?.title?.kind
    if (saved == null || kind == null) {
        val why = held.entryProblem ?: CallResult.Refused(null)
        return when {
            held.loading -> TitleContent.Loading
            held.gone -> TitleContent.Gone
            else -> TitleContent.Missing(why)
        }
    }
    val expected = held.sending.fold(saved) { entry, sent ->
        entry.expecting(sent.write, held.title, now.toInstant())
    }
    return TitleContent.Room(
        entry = held.rating?.let { expected.copy(rating = it) } ?: expected,
        kind = kind,
        now = now,
        title = held.title,
        failed = (held.titleProblem.takeIf { held.title == null } ?: held.entryProblem.takeIf { held.entry == null })
            .takeUnless { held.loading },
        ticksKnown = held.entry != null,
        behind = held.entryProblem.takeUnless { held.loading },
        sending = held.sending.map { it.write },
        showsFirst = held.showsFirst,
        places = held.places
    )
}

/** The shelf hears first of a change made elsewhere, but leaves out the ticks and the runs. */
private fun newest(onShelf: LibraryEntry?, whole: LibraryEntry?): LibraryEntry? = when {
    whole == null -> onShelf
    onShelf == null || !onShelf.updatedAt.isAfter(whole.updatedAt) -> whole
    else -> onShelf.copy(watchedEpisodes = whole.watchedEpisodes, runs = whole.runs)
}

/** Every status, the ones a title goes through first. */
internal val statuses: List<LibraryStatus> = listOf(
    LibraryStatus.wishlist,
    LibraryStatus.inProgress,
    LibraryStatus.onHold,
    LibraryStatus.finished,
    LibraryStatus.dropped
)
