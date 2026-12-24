package app.aaru.shelf

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.aaru.data.CallResult
import app.aaru.design.BETWEEN
import app.aaru.design.R as Design
import app.aaru.design.episodeCode
import app.aaru.design.positionWords
import app.aaru.rules.MediaKind
import app.aaru.rules.NowItem
import app.aaru.rules.NowStep

/** A Now card's line: how far along, a rewatch saying that it is one. */
@Composable
@ReadOnlyComposable
public fun progressWords(item: NowItem): String {
    val position = item.position?.let { positionWords(it) }
    val reads = item.kind == MediaKind.Book || item.kind == MediaKind.Manga
    if (item.run != null) {
        val again = stringResource(if (reads) R.string.position_rereading else R.string.position_rewatching)
        return listOfNotNull(again, position).joinToString(BETWEEN)
    }
    val pages = item.entry.title.pageCount
    return position ?: when {
        item.kind == MediaKind.Book && pages != null -> pluralStringResource(R.plurals.position_pages, pages, pages)
        reads -> stringResource(R.string.position_started)
        item.kind == MediaKind.Music -> stringResource(R.string.position_listening)
        else -> stringResource(R.string.position_watching)
    }
}

@Composable
@ReadOnlyComposable
public fun stepWords(step: NowStep, kind: MediaKind): String = when (step) {
    is NowStep.Tick -> stringResource(R.string.now_mark_episode, episodeCode(step.episode))
    is NowStep.Chapter -> stringResource(R.string.now_read_chapter, step.number)
    NowStep.Page -> stringResource(R.string.now_update_page)
    NowStep.Finish -> stringResource(kind.markDone)
}

@get:StringRes
private val MediaKind.markDone: Int
    get() = when (this) {
        MediaKind.Book, MediaKind.Manga -> R.string.now_mark_read
        MediaKind.Music -> R.string.now_mark_listened
        MediaKind.Film, MediaKind.Show, MediaKind.Anime -> R.string.now_mark_watched
    }

/** Why it did not load. */
@Composable
public fun failureWords(why: CallResult.Failure): String = when (why) {
    CallResult.Offline -> stringResource(Design.string.offline)
    is CallResult.Refused -> why.message ?: stringResource(Design.string.went_wrong)
}
