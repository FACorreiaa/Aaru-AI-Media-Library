package app.aaru.shelf

import android.content.res.Resources
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalResources
import app.aaru.api.generated.models.MediaType
import app.aaru.data.CallResult
import app.aaru.data.library.NowWrite
import app.aaru.design.R as Design
import app.aaru.design.Toast
import app.aaru.design.ToastTone
import app.aaru.design.label
import app.aaru.design.markedWords
import app.aaru.design.show
import app.aaru.rules.MediaKind
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest

/** Shows what each write came to, and takes back the one the user undoes. What only History undoes leads there. */
@Composable
public fun SaidToasts(said: Flow<Said>, toasts: SnackbarHostState, onUndo: (UUID) -> Unit, onHistory: () -> Unit = {}) {
    val words = LocalResources.current
    val undo by rememberUpdatedState(onUndo)
    val history by rememberUpdatedState(onHistory)
    LaunchedEffect(said, toasts, words) {
        said.collectLatest { came ->
            if (toasts.show(came.toast(words))) if (came is Said.InHistory) history() else came.undo?.let(undo)
        }
    }
}

public fun Said.toast(words: Resources): Toast {
    val undoWord = undo?.let { words.getString(Design.string.undo) }
    return when (this) {
        is Said.Stepped -> Toast(message(words), actionLabel = undoWord)

        is Said.Marked -> if (undo == null && result.entry.title.type == MediaType.show) {
            Toast(words.getString(Design.string.said_already), ToastTone.Quiet)
        } else {
            Toast(markedWords(words, result.entry, result.episodes), actionLabel = undoWord)
        }

        is Said.Episode -> Toast(message(words), actionLabel = undoWord)

        is Said.Season -> if (undo == null) {
            Toast(words.getString(Design.string.said_already), ToastTone.Quiet)
        } else {
            Toast(words.getString(R.string.said_season, number, title), actionLabel = undoWord)
        }

        is Said.Applied -> Toast(words.getString(R.string.said_applied, summary), actionLabel = undoWord)

        is Said.Added -> Toast(words.getString(Design.string.said_added, title, words.getString(status.label(kind))))

        is Said.InHistory -> Toast(message(words), actionLabel = words.getString(Design.string.history))

        Said.Undone -> Toast(words.getString(Design.string.said_undone), ToastTone.Quiet)

        is Said.Failed -> Toast(why.message(words), ToastTone.Problem)
    }
}

private fun Said.Episode.message(words: Resources): String {
    val code = words.getString(Design.string.episode_code, episode.season, episode.number)
    return words.getString(if (watched) R.string.said_episode else R.string.said_episode_not, code, title)
}

private fun Said.InHistory.message(words: Resources): String = when (this) {
    is Said.Removed -> words.getString(Design.string.removed, title)
    is Said.OffList -> words.getString(R.string.said_off_list, title, list)
    is Said.ListDeleted -> words.getString(R.string.said_list_deleted, name)
}

private fun Said.Stepped.message(words: Resources): String {
    val title = item.entry.title.title
    return when (step) {
        is NowWrite.Tick -> {
            val code = words.getString(Design.string.episode_code, step.episode.season, step.episode.number)
            words.getString(R.string.said_episode, code, title)
        }

        is NowWrite.Chapter -> words.getString(R.string.said_chapter, step.number, title)

        is NowWrite.Page -> words.getString(R.string.said_page, step.number, title)

        NowWrite.Finish -> words.getString(
            when (item.kind) {
                MediaKind.Book, MediaKind.Manga -> R.string.said_read
                MediaKind.Music -> R.string.said_listened
                MediaKind.Film, MediaKind.Show, MediaKind.Anime -> Design.string.said_watched
            },
            title
        )
    }
}

private fun CallResult.Failure.message(words: Resources): String = when (this) {
    CallResult.Offline -> words.getString(Design.string.offline)
    is CallResult.Refused -> message ?: words.getString(Design.string.said_not_saved)
}
