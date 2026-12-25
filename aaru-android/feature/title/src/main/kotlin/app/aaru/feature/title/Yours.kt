package app.aaru.feature.title

import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.aaru.api.generated.models.LibraryItemPatch
import app.aaru.design.AaruTheme
import app.aaru.design.SwitchRow
import app.aaru.rules.MediaKind
import java.math.BigDecimal
import java.math.RoundingMode

/** The user's own layer of the title: rating, owned, and how far a book or manga is. */
@Composable
internal fun YoursPanel(room: TitleContent.Room, on: ItemCallbacks, modifier: Modifier = Modifier) {
    val entry = room.entry
    Panel(modifier) {
        RatingSlider(entry.rating, on.onRate)
        Line()
        SwitchRow(stringResource(R.string.owned), entry.isOwned) { on.onChange(LibraryItemPatch(isOwned = it)) }
        when (room.kind) {
            MediaKind.Book -> {
                Line()
                NumberField(
                    stringResource(R.string.page),
                    entry.bookProgress?.page,
                    { on.onChange(LibraryItemPatch(bookPage = it)) },
                    outOf = entry.title.pageCount
                )
                NumberField(
                    stringResource(R.string.percent),
                    entry.bookProgress?.percent?.whole(),
                    { on.onChange(LibraryItemPatch(bookPercent = BigDecimal(it))) },
                    most = 100
                )
            }

            MediaKind.Manga -> {
                Line()
                NumberField(
                    stringResource(R.string.chapter),
                    entry.mangaProgress?.chapter,
                    { on.onChange(LibraryItemPatch(mangaChapter = it)) },
                    outOf = entry.title.chapterCount
                )
                NumberField(
                    stringResource(R.string.volume),
                    entry.mangaProgress?.volume,
                    { on.onChange(LibraryItemPatch(mangaVolume = it)) },
                    outOf = entry.title.volumeCount
                )
            }

            MediaKind.Film, MediaKind.Show, MediaKind.Anime, MediaKind.Music -> Unit
        }
    }
}

internal fun BigDecimal.whole(): Int = setScale(0, RoundingMode.HALF_UP).toInt()

@Composable
internal fun Line(modifier: Modifier = Modifier) = HorizontalDivider(modifier, color = AaruTheme.colors.line)

@Composable
internal fun NotesPanel(notes: String?, onNote: (String) -> Unit, modifier: Modifier = Modifier) {
    Panel(modifier) { NotesField(notes.orEmpty(), onNote) }
}
