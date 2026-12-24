package app.aaru.design

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.rules.MediaKind

/** The kind's shelf: "Films", "Music". */
@get:StringRes
public val MediaKind.label: Int
    get() = when (this) {
        MediaKind.Film -> R.string.kind_films
        MediaKind.Show -> R.string.kind_shows
        MediaKind.Anime -> R.string.kind_anime
        MediaKind.Manga -> R.string.kind_manga
        MediaKind.Book -> R.string.kind_books
        MediaKind.Music -> R.string.kind_music
    }

/** One of them: "Film", "Album". */
@get:StringRes
public val MediaKind.noun: Int
    get() = when (this) {
        MediaKind.Film -> R.string.kind_film
        MediaKind.Show -> R.string.kind_show
        MediaKind.Anime -> R.string.kind_anime
        MediaKind.Manga -> R.string.kind_manga
        MediaKind.Book -> R.string.kind_book
        MediaKind.Music -> R.string.kind_album
    }

@get:DrawableRes
public val MediaKind.icon: Int
    get() = when (this) {
        MediaKind.Film -> R.drawable.ic_kind_film
        MediaKind.Show -> R.drawable.ic_kind_show
        MediaKind.Anime -> R.drawable.ic_kind_anime
        MediaKind.Manga -> R.drawable.ic_kind_manga
        MediaKind.Book -> R.drawable.ic_kind_book
        MediaKind.Music -> R.drawable.ic_kind_music
    }

/** Width over height of the kind's art: a square album cover, a 2:3 poster for the rest. */
public val MediaKind.posterAspect: Float get() = if (this == MediaKind.Music) 1f else 2f / 3f

/** The status in the words of what it is on. With no kind, a mixed shelf's neutral words. */
@StringRes
public fun LibraryStatus.label(kind: MediaKind?): Int = when (this) {
    LibraryStatus.onHold -> R.string.status_on_hold
    LibraryStatus.dropped -> R.string.status_dropped
    LibraryStatus.wishlist -> words(kind).planned
    LibraryStatus.inProgress -> words(kind).active
    LibraryStatus.finished -> words(kind).done
}

private class StatusWords(
    @param:StringRes val planned: Int,
    @param:StringRes val active: Int,
    @param:StringRes val done: Int
)

private val neutral = StatusWords(R.string.status_planned, R.string.status_in_progress, R.string.status_finished)
private val watched = StatusWords(R.string.status_plan_to_watch, R.string.status_watching, R.string.status_watched)
private val read = StatusWords(R.string.status_plan_to_read, R.string.status_reading, R.string.status_read)
private val heard = StatusWords(R.string.status_plan_to_listen, R.string.status_listening, R.string.status_listened)

private fun words(kind: MediaKind?): StatusWords = when (kind) {
    null -> neutral
    MediaKind.Film, MediaKind.Show, MediaKind.Anime -> watched
    MediaKind.Book, MediaKind.Manga -> read
    MediaKind.Music -> heard
}
