package app.aaru.feature.library

import android.content.res.Resources
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalResources
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.data.CallResult
import app.aaru.data.library.MarkedWatched
import app.aaru.data.library.NowWrite
import app.aaru.design.R as Design
import app.aaru.design.Toast
import app.aaru.design.ToastTone
import app.aaru.design.show
import app.aaru.rules.MediaKind
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest

/** Shows what each write came to, and takes back the one the user undoes. */
@Composable
internal fun SaidToasts(said: Flow<Said>, toasts: SnackbarHostState, onUndo: (UUID) -> Unit) {
    val words = LocalResources.current
    val undo by rememberUpdatedState(onUndo)
    LaunchedEffect(said, toasts, words) {
        said.collectLatest { came -> if (toasts.show(came.toast(words))) came.undo?.let(undo) }
    }
}

internal fun Said.toast(words: Resources): Toast {
    val undoWord = undo?.let { words.getString(Design.string.undo) }
    return when (this) {
        is Said.Stepped -> Toast(message(words), actionLabel = undoWord)

        is Said.Marked -> if (undo == null && result.entry.title.type == MediaType.show) {
            Toast(words.getString(R.string.said_already), ToastTone.Quiet)
        } else {
            Toast(result.message(words), actionLabel = undoWord)
        }

        is Said.Removed -> Toast(words.getString(R.string.said_removed, title))

        Said.Undone -> Toast(words.getString(R.string.said_undone), ToastTone.Quiet)

        is Said.Failed -> Toast(why.message(words), ToastTone.Problem)
    }
}

private fun Said.Stepped.message(words: Resources): String {
    val title = item.entry.title.title
    return when (step) {
        is NowWrite.Tick -> {
            val code = words.getString(R.string.episode_code, step.episode.season, step.episode.number)
            words.getString(R.string.said_episode, code, title)
        }

        is NowWrite.Chapter -> words.getString(R.string.said_chapter, step.number, title)

        is NowWrite.Page -> words.getString(R.string.said_page, step.number, title)

        NowWrite.Finish -> words.getString(
            when (item.kind) {
                MediaKind.Book, MediaKind.Manga -> R.string.said_read
                MediaKind.Music -> R.string.said_listened
                MediaKind.Film, MediaKind.Show, MediaKind.Anime -> R.string.said_watched
            },
            title
        )
    }
}

/** A show with more to come is caught up, not finished. */
private fun MarkedWatched.message(words: Resources): String {
    val title = entry.title.title
    return when {
        entry.status == LibraryStatus.finished && episodes == 0 -> words.getString(R.string.said_watched, title)

        entry.status == LibraryStatus.finished ->
            words.getQuantityString(R.plurals.said_episodes, episodes, episodes, title)

        episodes == 0 -> words.getString(R.string.said_caught_up, title)

        else -> words.getQuantityString(R.plurals.said_caught_up_on, episodes, episodes)
    }
}

private fun CallResult.Failure.message(words: Resources): String = when (this) {
    CallResult.Offline -> words.getString(Design.string.offline)
    is CallResult.Refused -> message ?: words.getString(R.string.said_not_saved)
}
