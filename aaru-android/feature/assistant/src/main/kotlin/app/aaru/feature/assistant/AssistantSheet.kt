package app.aaru.feature.assistant

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.design.AaruTheme
import app.aaru.design.AskedFrom

/**
 * The card the owl opens (ASK-009), over whatever is on the screen. A sheet is a window of its own, so Back, a
 * swipe or a tap beside it closes the card and nothing under it. [from] is where it was opened. Turning the phone
 * keeps it open, and its answer coming.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun AssistantSheet(model: AssistantViewModel, from: AskedFrom, onClosed: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(model) {
        if (!opened) model.open()
        opened = true
    }
    val close = {
        model.close()
        onClosed()
    }
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(close, sheetState = sheet, containerColor = AaruTheme.colors.surface) {
        AssistantCard(
            state,
            CardCallbacks(
                onSend = { model.send(it, from) },
                onNewChat = model::startOver,
                onClose = close,
                onAllow = model::allow,
                onNotNow = { if (state.reviewing) model.review(false) else close() },
                onReview = { model.review(true) }
            )
        )
    }
}
