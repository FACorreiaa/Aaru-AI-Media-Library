package app.aaru.design

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.rules.Position
import java.text.NumberFormat

/** Between two facts on one line. */
public const val BETWEEN: String = " · "

/** A count the way the reader's language writes it: "2,001". */
@Composable
@ReadOnlyComposable
public fun numeral(count: Int): String =
    NumberFormat.getIntegerInstance(LocalLocale.current.platformLocale).format(count)

/** "S1 · E4". */
@Composable
@ReadOnlyComposable
public fun episodeCode(episode: EpisodeRef): String =
    stringResource(R.string.episode_code, episode.season, episode.number)

/** "3 of 9 episodes", "Ch. 112 of 364 · Vol. 12", "Page 120 of 412", "43%". */
@Composable
@ReadOnlyComposable
public fun positionWords(position: Position): String = when (position) {
    is Position.Episodes ->
        pluralStringResource(R.plurals.position_episodes, position.aired, position.watched, position.aired)

    is Position.Percent -> stringResource(R.string.position_percent, position.percent)

    is Position.Page ->
        position.pages?.let { stringResource(R.string.position_page_of, position.page, it) }
            ?: stringResource(R.string.position_page, position.page)

    is Position.Chapters -> {
        val chapters = position.chapters
        val chapter = position.chapter?.let {
            if (chapters == null) {
                stringResource(R.string.position_chapter, it)
            } else {
                stringResource(R.string.position_chapter_of, it, chapters)
            }
        }
        val volume = position.volume?.let { stringResource(R.string.position_volume, it) }
        listOfNotNull(chapter, volume).joinToString(BETWEEN)
    }
}

/** What marking the whole title watched came to. A show with more to come is caught up, not finished. */
public fun markedWords(words: Resources, entry: LibraryEntry, episodes: Int): String {
    val title = entry.title.title
    return when {
        entry.status == LibraryStatus.finished && episodes == 0 -> words.getString(R.string.said_watched, title)

        entry.status == LibraryStatus.finished ->
            words.getQuantityString(R.plurals.said_episodes, episodes, episodes, title)

        episodes == 0 -> words.getString(R.string.said_caught_up, title)

        else -> words.getQuantityString(R.plurals.said_caught_up_on, episodes, episodes)
    }
}
