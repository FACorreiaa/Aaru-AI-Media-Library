package app.aaru.feature.title

import app.aaru.api.generated.models.BookProgress
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryItemPatch
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MangaProgress
import app.aaru.api.generated.models.ShowProgress
import app.aaru.api.generated.models.TitleDetail
import app.aaru.data.title.TitleWrite
import app.aaru.rules.aired
import java.time.Instant
import java.util.UUID

/** The entry as it will be once [write] is saved, so a tap shows at once. The server's answer replaces it. */
internal fun LibraryEntry.expecting(write: TitleWrite, title: TitleDetail?, now: Instant): LibraryEntry = when (write) {
    is TitleWrite.Item -> with(write.patch)

    is TitleWrite.Tick -> ticking(write.run) { if (write.watched) it + write.episode else it - write.episode }

    is TitleWrite.Season -> {
        val season = title?.seasons?.find { it.number == write.number }
        if (season == null) this else ticking(write.run) { it + title.aired(season, now) }
    }

    is TitleWrite.Show -> {
        val all = ticking(write.run) { it + title?.aired(now).orEmpty() }
        if (write.run == null) all.copy(status = LibraryStatus.finished) else all
    }

    // How a rewatch or reread starts and ends is for the server to say.
    is TitleWrite.StartRun, is TitleWrite.Run, is TitleWrite.DeleteRun -> this
}

private fun LibraryEntry.with(patch: LibraryItemPatch): LibraryEntry {
    val cleared = patch.clear.orEmpty()
    val book = when {
        patch.bookPage != null -> BookProgress(page = patch.bookPage)
        patch.bookPercent != null -> BookProgress(percent = patch.bookPercent)
        else -> bookProgress
    }
    val chapter = patch.mangaChapter ?: mangaProgress?.chapter
    val volume = patch.mangaVolume ?: mangaProgress?.volume
    return copy(
        status = patch.status ?: status,
        rating = if (LibraryItemPatch.Clear.rating in cleared) null else patch.rating ?: rating,
        notes = if (LibraryItemPatch.Clear.notes in cleared) null else patch.notes ?: notes,
        isOwned = patch.isOwned ?: isOwned,
        bookProgress = book,
        mangaProgress = if (chapter == null && volume == null) null else MangaProgress(chapter, volume)
    )
}

/** Changes the ticks of the first watch, or of the open rewatch [run], and the count that goes with them. */
private fun LibraryEntry.ticking(run: UUID?, change: (Set<EpisodeRef>) -> Set<EpisodeRef>): LibraryEntry {
    val before = if (run == null) watchedEpisodes else runs?.find { it.id == run }?.watchedEpisodes
    val ticks = change(before.orEmpty().toSet())
    if (run == null) return copy(watchedEpisodes = ticks.toList(), progress = progress?.counting(ticks))
    return copy(
        runs = runs?.map { if (it.id == run) it.copy(watchedEpisodes = ticks.toList()) else it },
        activeRun = activeRun?.let { it.copy(progress = it.progress?.counting(ticks)) }
    )
}

/** Specials are ticked and never counted. */
private fun ShowProgress.counting(ticks: Set<EpisodeRef>) = copy(watchedCount = ticks.count { it.season > 0 })
