package app.aaru.feature.library

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.aaru.design.BETWEEN
import app.aaru.design.episodeCode
import app.aaru.design.positionWords
import app.aaru.rules.MediaKind
import app.aaru.rules.NowGroup
import app.aaru.rules.NowItem
import app.aaru.rules.NowStep

/** A Now card's line: how far along, a rewatch saying that it is one. */
@Composable
@ReadOnlyComposable
internal fun progressWords(item: NowItem): String {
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
internal fun stepWords(step: NowStep, kind: MediaKind): String = when (step) {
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

@get:StringRes
internal val NowGroup.label: Int
    get() = when (this) {
        NowGroup.Watching -> R.string.now_watching
        NowGroup.Reading -> R.string.now_reading
        NowGroup.Listening -> R.string.now_listening
    }
