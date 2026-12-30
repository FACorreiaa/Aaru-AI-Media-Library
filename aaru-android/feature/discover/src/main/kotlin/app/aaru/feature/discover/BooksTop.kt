package app.aaru.feature.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.SectionTitle
import app.aaru.design.card
import app.aaru.design.label
import app.aaru.rules.MediaKind
import app.aaru.shelf.CaptureCard
import java.text.NumberFormat

/** Above the shelf of books: this year's reading, the captures that wait, and the import box until there is a book. */
internal fun LazyListScope.booksTop(books: BooksState, on: KindCallbacks, composer: @Composable () -> Unit) {
    if (books.hasYear) item("year") { YearCard(books, Modifier.padding(horizontal = AaruSpace.large)) }
    if (books.waiting.isNotEmpty()) {
        item("waiting") {
            Column(
                Modifier.padding(horizontal = AaruSpace.large),
                verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)
            ) { books.waiting.forEach { CaptureCard(it) { on.to.onImport(it.id) } } }
        }
    }
    if (books.none) {
        item("import") {
            ImportBox({ on.to.onImport(null) }, Modifier.padding(horizontal = AaruSpace.large), composer)
        }
    }
}

/** The [composer], and the way to a Goodreads export. */
@Composable
private fun ImportBox(onExport: () -> Unit, modifier: Modifier, composer: @Composable () -> Unit) =
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
        composer()
        TextButton(onExport) { Text(stringResource(R.string.kind_goodreads)) }
    }

/** The import box once there are books. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportBooksSheet(onExport: () -> Unit, onClose: () -> Unit, composer: @Composable () -> Unit) {
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(onClose, sheetState = sheet, containerColor = AaruTheme.colors.paper) {
        ImportBooks(onExport, composer)
    }
}

@Composable
internal fun ImportBooks(onExport: () -> Unit, composer: @Composable () -> Unit) = Column(
    Modifier
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = AaruSpace.large)
        .padding(bottom = AaruSpace.large),
    verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)
) {
    SectionTitle(stringResource(R.string.kind_import))
    ImportBox(onExport, Modifier, composer)
}

@Composable
private fun YearCard(books: BooksState, modifier: Modifier) = Column(
    modifier
        .fillMaxWidth()
        .card()
        .padding(AaruSpace.large)
        .semantics(mergeDescendants = true) { },
    verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)
) {
    val number = NumberFormat.getIntegerInstance(LocalLocale.current.platformLocale)
    val figures = listOf(
        books.read to R.string.kind_read_this_year,
        books.reading to LibraryStatus.inProgress.label(MediaKind.Book),
        books.planned to LibraryStatus.wishlist.label(MediaKind.Book)
    )
    // Three words of large text do not fit beside each other on a phone.
    figures.chunked(if (LocalDensity.current.fontScale > LARGE_TEXT) 1 else figures.size).forEach { line ->
        Row(horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
            line.forEach { (count, of) ->
                Column(Modifier.weight(1f)) {
                    Text(
                        number.format(count),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Muted(stringResource(of), small = true)
                }
            }
        }
    }
}

private const val LARGE_TEXT = 1.3f
