package app.aaru.feature.assistant

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.api.generated.models.CatalogHit
import app.aaru.design.AaruTheme
import app.aaru.design.AskedFrom
import app.aaru.shelf.CatalogTaps
import app.aaru.shelf.SaidToasts
import java.time.Instant

/**
 * The card the owl opens (ASK-009), over whatever is on the screen. A sheet is a window of its own, so Back, a
 * swipe or a tap beside it closes the card and nothing under it. [from] is where it was opened. Turning the phone
 * keeps it open, and its answer coming.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AssistantSheet(
    model: AssistantViewModel,
    chats: ChatsViewModel,
    from: AskedFrom,
    places: AssistantPlaces,
    onList: (CatalogHit) -> Unit,
    onClosed: () -> Unit
) {
    val state by model.state.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    val browser = LocalUriHandler.current
    val context = LocalContext.current
    var opened by rememberSaveable { mutableStateOf(false) }
    val level = model.talking.level.collectAsStateWithLifecycle()
    // It answers at once when the user has decided before; what they said is asked again where it matters.
    val mayListen = rememberLauncherForActivityResult(RequestPermission()) { model.talking.listen(from) }
    val talk = { if (model.talking.canStart) mayListen.launch(Manifest.permission.RECORD_AUDIO) }
    val picking = rememberFilePicking(state.files.room, model.files)
    LaunchedEffect(model) {
        if (!opened) {
            model.open(from)
            chats.list(inCard = false)
            if (from.aloud) talk()
        }
        opened = true
    }
    val close = {
        chats.list(inCard = false)
        model.close()
        onClosed()
    }
    val leaves by rememberUpdatedState(close)
    LaunchedEffect(places) { places.interrupted.collect { leaves() } }
    SaidToasts(model.said, toasts, model::undo)
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(close, sheetState = sheet, containerColor = AaruTheme.colors.surface) {
        AssistantCard(
            state,
            CardCallbacks(
                composer = ComposerCallbacks(
                    onSend = { model.send(it, from) },
                    voice = VoiceCallbacks(talk, model.talking::done, model.talking::mute) {
                        runCatching { context.startActivity(appSettings(context.packageName)) }
                    },
                    files = picking
                ),
                onNewChat = {
                    chats.list(inCard = false)
                    model.startOver()
                },
                onClose = close,
                sharing = SharingCallbacks(
                    onAllow = model::allow,
                    onNotNow = { if (state.reviewing) model.review(false) else close() },
                    onReview = { model.review(true) }
                ),
                parts = partCallbacks(model, places, onList, close) { page ->
                    // A phone with no browser has nowhere to open it.
                    runCatching { browser.openUri(page) }
                },
                chats = listCallbacks(model, chats)
            ),
            chats = listed(chats),
            toasts = toasts,
            level = { level.value },
            opensTyping = from.question == null && !(from.aloud && state.voice.isOn)
        )
    }
}

private fun listCallbacks(model: AssistantViewModel, chats: ChatsViewModel) = ChatsCallbacks(
    onList = { inCard ->
        if (inCard) model.talking.stop()
        chats.list(inCard)
    },
    onRefresh = chats::refresh,
    onMore = chats::more,
    onOpen = chats::open,
    onDelete = chats::delete
)

@Composable
private fun listed(chats: ChatsViewModel): CardChats {
    val isListed by chats.isListed.collectAsStateWithLifecycle()
    val state by chats.state.collectAsStateWithLifecycle()
    val now = remember(state.chats) { Instant.now() }
    return CardChats(isListed, state, now)
}

private fun appSettings(app: String) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app, null))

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
