package app.aaru.feature.title

import android.content.res.Resources
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalResources
import app.aaru.api.generated.models.LibraryItemPatch
import app.aaru.api.generated.models.LibraryItemPatch.Clear
import app.aaru.data.CallResult
import app.aaru.data.title.TitleWrite
import app.aaru.data.title.Written
import app.aaru.design.R as Design
import app.aaru.design.Toast
import app.aaru.design.ToastTone
import app.aaru.design.label
import app.aaru.design.markedWords
import app.aaru.design.show
import app.aaru.rules.MediaKind
import app.aaru.rules.kind
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest

/** Shows what each write came to, and takes back the one the user undoes. */
@Composable
internal fun ToldToasts(
    told: Flow<Told>,
    toasts: SnackbarHostState,
    onUndo: (UUID) -> Unit,
    onRemoved: (String) -> Unit,
    onFinished: () -> Unit
) {
    val words = LocalResources.current
    val undo by rememberUpdatedState(onUndo)
    val removed by rememberUpdatedState(onRemoved)
    val finished by rememberUpdatedState(onFinished)
    LaunchedEffect(told, toasts, words) {
        told.collectLatest { came ->
            if (came is Told.Wrote && came.finished) finished()
            when (came) {
                is Told.Removed -> removed(came.title)
                else -> came.toast(words)?.let { if (toasts.show(it)) came.undo?.let(undo) }
            }
        }
    }
}

/** Null when the page is closing: what is under it says so. */
internal fun Told.toast(words: Resources): Toast? = when (this) {
    is Told.Wrote -> if (undo == null && write is TitleWrite.Show && write.run == null) {
        Toast(words.getString(Design.string.said_already), ToastTone.Quiet)
    } else {
        Toast(words.message(this), actionLabel = undo?.let { words.getString(Design.string.undo) })
    }

    Told.Undone -> Toast(words.getString(Design.string.said_undone), ToastTone.Quiet)

    is Told.Failed -> Toast(
        when (why) {
            CallResult.Offline -> words.getString(Design.string.offline)
            is CallResult.Refused -> why.message ?: words.getString(Design.string.said_not_saved)
        },
        ToastTone.Problem
    )

    is Told.Removed -> null
}

private fun Resources.message(wrote: Told.Wrote): String {
    val entry = wrote.result.entry
    val title = entry.title.title
    // The tick that ends a rewatch says so: its undo takes back both.
    val ended = entry.activeRun == null
    return when (val write = wrote.write) {
        is TitleWrite.Item -> message(write.patch, wrote.result)

        is TitleWrite.Tick -> if (write.run != null && ended) {
            getString(R.string.told_finished_watch, title)
        } else {
            val code = getString(Design.string.episode_code, write.episode.season, write.episode.number)
            getString(write.words, code)
        }

        is TitleWrite.Season -> when {
            write.run == null -> getString(R.string.told_season, write.number)
            ended -> getString(R.string.told_finished_watch, title)
            else -> getString(R.string.told_season_again, write.number)
        }

        is TitleWrite.Show -> if (write.run == null) {
            markedWords(this, entry, wrote.result.episodes)
        } else {
            getString(R.string.told_finished_watch, title)
        }

        is TitleWrite.StartRun, is TitleWrite.Run, is TitleWrite.DeleteRun -> runMessage(wrote)
    }
}

/** What became of a rewatch, or of a reread. */
private fun Resources.runMessage(wrote: Told.Wrote): String {
    val write = wrote.write
    val about = wrote.result.entry.title
    val (watch, read) = when {
        write is TitleWrite.StartRun && write.log -> R.string.told_logged_watch to R.string.told_logged_read

        write is TitleWrite.StartRun -> R.string.told_started_watch to R.string.told_started_read

        write is TitleWrite.Run && write.patch.finished != true ->
            return progress(write.patch.bookPage, write.patch.mangaChapter, null)

        write is TitleWrite.Run -> R.string.told_finished_watch to R.string.told_finished_read

        wrote.stopped -> R.string.told_stopped_watch to R.string.told_stopped_read

        else -> R.string.told_removed_watch to R.string.told_removed_read
    }
    val reads = about.kind == MediaKind.Book || about.kind == MediaKind.Manga
    return getString(if (reads) read else watch, about.title)
}

private val TitleWrite.Tick.words: Int
    get() = when {
        run == null && watched -> R.string.told_watched
        run == null -> R.string.told_not_watched
        watched -> R.string.told_rewatched
        else -> R.string.told_not_rewatched
    }

/** The page sends one field at a time. */
private fun Resources.message(patch: LibraryItemPatch, result: Written): String {
    val rating = patch.rating
    val percent = patch.bookPercent
    return when {
        // What the server made of it: a show with more to come goes back to Watching.
        patch.status != null -> {
            val status = getString(result.entry.status.label(result.entry.title.kind))
            getString(R.string.told_status, result.entry.title.title, status)
        }

        rating != null -> getString(R.string.told_rated, ratingWords(rating, configuration.locales[0]))

        patch.clear?.contains(Clear.rating) == true -> getString(R.string.told_rating_cleared)

        patch.isOwned != null -> getString(if (patch.isOwned == true) R.string.told_owned else R.string.told_not_owned)

        patch.notes != null -> getString(R.string.told_note)

        patch.clear?.contains(Clear.notes) == true -> getString(R.string.told_note_removed)

        percent != null -> getString(R.string.told_percent, percent.whole())

        else -> progress(patch.bookPage, patch.mangaChapter, patch.mangaVolume)
    }
}

private fun Resources.progress(page: Int?, chapter: Int?, volume: Int?): String = when {
    page != null -> getString(R.string.told_page, page)
    chapter != null -> getString(R.string.told_chapter, chapter)
    volume != null -> getString(R.string.told_volume, volume)
    else -> getString(R.string.told_saved)
}
