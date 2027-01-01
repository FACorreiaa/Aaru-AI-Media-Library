package app.aaru.feature.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.Refreshes
import app.aaru.design.SectionTitle
import app.aaru.design.Segments
import app.aaru.design.StaysAtStart
import app.aaru.rules.LibraryIndex
import app.aaru.rules.ListenRank
import app.aaru.rules.ListenSpan
import java.time.ZonedDateTime
import java.util.UUID

/** [onOpen] opens an album of the library. [onRecent] and [onTop] read one list again. */
internal class ListensCallbacks(
    val onOpen: (UUID) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRecent: () -> Unit = {},
    val onMore: () -> Unit = {},
    val onTop: () -> Unit = {},
    val choose: ChooseCallbacks = ChooseCallbacks()
)

internal class ChooseCallbacks(val onRank: (ListenRank) -> Unit = {}, val onSpan: (ListenSpan) -> Unit = {})

/** What was played and what was played most: side by side where there is room, else behind a switch. */
@Composable
internal fun ListensPane(state: ListensState, library: LibraryIndex, now: ZonedDateTime, on: ListensCallbacks) {
    var showsTop by rememberSaveable { mutableStateOf(false) }
    val scrolls = listOf(rememberLazyListState(), rememberLazyListState())
    StaysAtStart(scrolls[0], state.recent.run { listOf(problem, listens?.firstOrNull()?.id) })
    val recent: LazyListScope.() -> Unit = { recentListens(state.recent, library, now, on) }
    val top: LazyListScope.() -> Unit = { topListens(state.top, library, on) }
    Refreshes(state.loading, on.onRefresh) {
        BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
            if (maxWidth >= SIDE_BY_SIDE) {
                Row(Modifier.widthIn(max = WIDEST).fillMaxHeight()) {
                    LazyColumn(Modifier.weight(1f), scrolls[0], MARGINS, verticalArrangement = BETWEEN_ROWS) {
                        item("title") { SectionTitle(stringResource(R.string.listens_recent)) }
                        recent()
                    }
                    LazyColumn(Modifier.weight(1f), scrolls[1], MARGINS, verticalArrangement = BETWEEN_ROWS) {
                        item("title") { SectionTitle(stringResource(R.string.listens_top)) }
                        top()
                    }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Segments(
                        listOf(
                            false to stringResource(R.string.listens_recent),
                            true to stringResource(R.string.listens_top)
                        ),
                        showsTop,
                        { showsTop = it },
                        stringResource(R.string.listens_view)
                    )
                    Box(Modifier.weight(1f)) {
                        LazyColumn(
                            Modifier.fillMaxSize(),
                            scrolls[if (showsTop) 1 else 0],
                            MARGINS,
                            verticalArrangement = BETWEEN_ROWS
                        ) { if (showsTop) top() else recent() }
                    }
                }
            }
        }
    }
}

private val MARGINS = PaddingValues(AaruSpace.large, AaruSpace.medium, AaruSpace.large, AaruSpace.section)
private val BETWEEN_ROWS = Arrangement.spacedBy(AaruSpace.medium)
private val SIDE_BY_SIDE = 720.dp
private val WIDEST = 1000.dp
