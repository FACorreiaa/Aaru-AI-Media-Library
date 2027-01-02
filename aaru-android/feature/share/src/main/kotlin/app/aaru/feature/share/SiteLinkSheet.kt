package app.aaru.feature.share

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import app.aaru.api.generated.models.Concert
import app.aaru.api.generated.models.SportEvent
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.rules.SiteLink
import java.util.UUID
import kotlinx.coroutines.launch

/** How other features draw what a link can show. [concert] takes what opens its tickets. */
public class SharedFaces(
    public val event: @Composable (SportEvent) -> Unit = {},
    public val concert: @Composable (Concert, (String) -> Unit) -> Unit = { _, _ -> }
)

/**
 * Where a link's page leads, once it has closed.
 *
 * @property onSignIn to Welcome, with the link to open again after it.
 */
public class SiteLinkPlaces(
    public val onClose: () -> Unit,
    public val onSignIn: (SiteLink) -> Unit,
    public val onTitle: (UUID) -> Unit,
    public val onEvent: (String) -> Unit
)

/** What [link] leads to, over whatever the app shows. Closing it forgets what it read. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun SiteLinkSheet(link: SiteLink, signedIn: Boolean, faces: SharedFaces, places: SiteLinkPlaces): Unit =
    key(link, signedIn) {
        val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
        val scope = rememberCoroutineScope()
        val leave = { then: () -> Unit ->
            scope.launch { sheet.hide() }.invokeOnCompletion { then() }
            Unit
        }
        val models = rememberViewModelStoreOwner()
        ModalBottomSheet(places.onClose, sheetState = sheet, containerColor = AaruTheme.colors.paper) {
            CompositionLocalProvider(LocalViewModelStoreOwner provides models) {
                when (link) {
                    is SiteLink.Invite -> Invite(link, onClose = { leave(places.onClose) })
                    is SiteLink.Share -> Share(link, signedIn, faces, places, leave)
                }
            }
        }
    }

@Composable
private fun Invite(link: SiteLink.Invite, onClose: () -> Unit) {
    val model = hiltViewModel<InviteViewModel, InviteViewModel.Factory> { it.create(link.code) }
    val state by model.state.collectAsStateWithLifecycle()
    val on = remember(model) { InviteCallbacks(model::load, model::addsTitle, model::accept, onClose) }
    SheetPage { InvitePage(state, model.handle, on) }
}

@Composable
private fun Share(
    link: SiteLink.Share,
    signedIn: Boolean,
    faces: SharedFaces,
    places: SiteLinkPlaces,
    leave: (() -> Unit) -> Unit
) {
    val model = hiltViewModel<ShareViewModel, ShareViewModel.Factory> { it.create(link, signedIn) }
    val state by model.state.collectAsStateWithLifecycle()
    val browser = LocalUriHandler.current
    var noBrowser by remember { mutableStateOf(false) }
    val on = remember(model, places, browser) {
        ShareCallbacks(
            onRetry = model::load,
            onAdd = model::add,
            onSignIn = { add -> leave { places.onSignIn(link.copy(add = add)) } },
            onTitle = { leave { places.onTitle(it) } },
            onEvent = { leave { places.onEvent(it) } },
            onWeb = { page -> noBrowser = runCatching { browser.openUri(page) }.isFailure }
        )
    }
    SheetPage { SharePage(link.code, state.copy(noBrowser = noBrowser), faces, on) }
}

/** Scrolls, so that the button stays reachable at large text sizes and over the keyboard. */
@Composable
internal fun SheetPage(content: @Composable () -> Unit) = Column(
    Modifier
        .fillMaxWidth()
        .imePadding()
        .verticalScroll(rememberScrollState()),
    horizontalAlignment = Alignment.CenterHorizontally
) {
    Column(
        Modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth()
            .padding(horizontal = AaruSpace.xlarge)
            .padding(bottom = AaruSpace.xxlarge)
    ) { content() }
}
