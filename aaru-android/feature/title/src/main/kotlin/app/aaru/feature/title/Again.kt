package app.aaru.feature.title

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import app.aaru.api.generated.models.LibraryRun
import app.aaru.api.generated.models.LibraryRunPatch
import app.aaru.api.generated.models.LibraryRunSummary
import app.aaru.api.generated.models.MediaType
import app.aaru.data.title.TitleWrite
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.BETWEEN
import app.aaru.design.CompactButton
import app.aaru.design.CompactOutlineButton
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.SwitchRow
import app.aaru.design.positionWords
import app.aaru.rules.MediaKind
import app.aaru.rules.Position
import app.aaru.rules.mayRevisit

/** Whether the page has anything to say about watching or reading it again. */
internal val TitleContent.Room.hasAgain: Boolean
    get() = entry.mayRevisit || entry.activeRun != null || pastRuns.isNotEmpty()

/**
 * Rewatches and rereads (LIB-008). Before one: start it, or log one already done. During one: how far
 * it is, and finishing or stopping it. Then the finished ones, each removable.
 */
@Composable
internal fun AgainPanel(room: TitleContent.Room, on: TitleCallbacks, modifier: Modifier = Modifier) {
    val again = on.again
    val reads = room.isRead
    Panel(modifier) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            PanelTitle(stringResource(if (reads) R.string.again_read else R.string.again_watch))
            room.entry.revisitCount?.takeIf { it > 0 }?.let {
                Muted(stringResource(if (reads) R.string.again_read_times else R.string.again_watched_times, it + 1))
            }
        }
        val open = room.entry.activeRun
        if (open != null) {
            OpenRun(room, open, on)
        } else if (room.entry.mayRevisit) {
            Buttons {
                // A film is watched in one go, so it is only logged.
                if (room.entry.title.type != MediaType.movie) {
                    CompactOutlineButton({ again.onWrite(TitleWrite.StartRun(log = false)) }, enabled = !room.runBusy) {
                        Text(stringResource(if (reads) R.string.again_start_read else R.string.again_start_watch))
                    }
                }
                CompactOutlineButton({ again.onWrite(TitleWrite.StartRun(log = true)) }, enabled = !room.runBusy) {
                    Text(stringResource(if (reads) R.string.again_log_read else R.string.again_log_watch))
                }
            }
        }
        room.pastRuns.forEachIndexed { index, run ->
            Line()
            PastRun(room, run, number = room.pastRuns.size - index) { again.onWrite(TitleWrite.DeleteRun(run.id)) }
        }
    }
}

@Composable
private fun OpenRun(room: TitleContent.Room, run: LibraryRunSummary, on: TitleCallbacks) {
    val again = on.again
    val reads = room.isRead
    val change = { patch: LibraryRunPatch -> again.onWrite(TitleWrite.Run(run.id, patch)) }
    Column {
        Text(
            stringResource(if (reads) R.string.again_reading else R.string.again_watching),
            fontWeight = FontWeight.Medium
        )
        Muted(runWords(room, run))
    }
    if (room.isShow) SwitchRow(stringResource(R.string.again_first), room.showsFirst, onChange = again.onShowFirst)
    if (room.kind == MediaKind.Book) {
        NumberField(
            stringResource(R.string.page),
            run.bookProgress?.page,
            { change(LibraryRunPatch(bookPage = it)) },
            outOf = room.entry.title.pageCount
        )
    }
    if (room.kind == MediaKind.Manga) {
        NumberField(
            stringResource(R.string.chapter),
            run.mangaProgress?.chapter,
            { change(LibraryRunPatch(mangaChapter = it)) },
            outOf = room.entry.title.chapterCount
        )
    }
    Buttons {
        val finish = when {
            room.isShow -> R.string.again_all
            reads -> R.string.again_finish_read
            else -> R.string.again_finish_watch
        }
        CompactButton(
            {
                if (room.isShow) {
                    again.onWrite(TitleWrite.Show(run.id))
                } else {
                    change(LibraryRunPatch(finished = true))
                }
            },
            enabled = !room.runBusy
        ) { Text(stringResource(finish)) }
        CompactOutlineButton({ again.onWrite(TitleWrite.DeleteRun(run.id)) }, enabled = !room.runBusy) {
            Text(
                stringResource(if (reads) R.string.again_stop_read else R.string.again_stop_watch),
                color = if (room.runBusy) AaruTheme.colors.muted else AaruTheme.colors.danger
            )
        }
    }
}

@Composable
private fun Buttons(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.small)
    ) { content() }
}

/** "Started Dec 19 · 3 of 10 episodes". */
@Composable
private fun runWords(room: TitleContent.Room, run: LibraryRunSummary): String {
    val day = shortDay(run.startedAt, room.now.zone, LocalLocale.current.platformLocale)
    val progress = run.progress?.takeIf { it.airedCount > 0 }
    return listOfNotNull(
        stringResource(R.string.again_started, day),
        progress?.let { positionWords(Position.Episodes(it.watchedCount, it.airedCount)) }
    ).joinToString(BETWEEN)
}

@Composable
private fun PastRun(room: TitleContent.Room, run: LibraryRun, number: Int, onRemove: () -> Unit) {
    val name = stringResource(if (room.isRead) R.string.again_nth_read else R.string.again_nth_watch, number)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name)
            Muted(day(run.finishedAt ?: run.startedAt, room.now.zone, LocalLocale.current.platformLocale))
            run.notes?.let { Muted(it) }
        }
        IconButton(onRemove, enabled = !room.runBusy) {
            Icon(
                painterResource(Design.drawable.ic_delete),
                stringResource(R.string.again_remove, name),
                tint = AaruTheme.colors.muted
            )
        }
    }
}
