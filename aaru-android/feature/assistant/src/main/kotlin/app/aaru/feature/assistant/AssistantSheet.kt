package app.aaru.feature.assistant

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.api.generated.models.CatalogHit
import app.aaru.design.AaruTheme
import app.aaru.design.AskedFrom
import app.aaru.shelf.CatalogTaps
import app.aaru.shelf.SaidToasts

/**
 * The card the owl opens (ASK-009), over whatever is on the screen. A sheet is a window of its own, so Back, a
 * swipe or a tap beside it closes the card and nothing under it. [from] is where it was opened. Turning the phone
 * keeps it open, and its answer coming.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AssistantSheet(
    model: AssistantViewModel,
    from: AskedFrom,
    places: AssistantPlaces,
    onList: (CatalogHit) -> Unit,
    onClosed: () -> Unit
) {
    val state by model.state.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    val browser = LocalUriHandler.current
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(model) {
        if (!opened) model.open()
        opened = true
    }
    val close = {
        model.close()
        onClosed()
    }
    SaidToasts(model.said, toasts, model::undo)
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(close, sheetState = sheet, containerColor = AaruTheme.colors.surface) {
        AssistantCard(
            state,
            CardCallbacks(
                onSend = { model.send(it, from) },
                onNewChat = model::startOver,
                onClose = close,
                sharing = SharingCallbacks(
                    onAllow = model::allow,
                    onNotNow = { if (state.reviewing) model.review(false) else close() },
                    onReview = { model.review(true) }
                ),
                parts = partCallbacks(model, places, onList, close) { page ->
                    // A phone with no browser has nowhere to open it.
                    runCatching { browser.openUri(page) }
                }
            ),
            toasts = toasts
        )
    }
}

/** A page of the app opens once the card is closed; the lists and the browser open over it. */
private fun partCallbacks(
    model: AssistantViewModel,
    places: AssistantPlaces,
    onList: (CatalogHit) -> Unit,
    close: () -> Unit,
    onPage: (String) -> Unit
): PartCallbacks {
    fun <T> leaving(open: (T) -> Unit): (T) -> Unit = { to ->
        close()
        open(to)
    }
    return PartCallbacks(
        titles = CatalogTaps(leaving(places.onOpen), leaving(places.onHit), model::add, onList),
        onAnswer = model::answer,
        onUndo = model::undo,
        onImport = leaving(places.onImport),
        onHistory = {
            close()
            places.onHistory()
        },
        onPage = onPage
    )
}
