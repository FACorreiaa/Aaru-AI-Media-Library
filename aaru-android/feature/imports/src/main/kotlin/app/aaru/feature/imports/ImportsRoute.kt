package app.aaru.feature.imports

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.aaru.design.show
import app.aaru.rules.ImportAsk
import app.aaru.rules.ImportSource
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Every way to bring a history in, and every import there was. */
@Composable
public fun ImportsRoute(places: ImportsPlaces, modifier: Modifier = Modifier) {
    val model = hiltViewModel<ImportsViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), model::picked)
    WhileInView(model) { model.watch() }
    BegunEffect(model.begun, toasts, places.onImport, model::noApp)
    ImportsScreen(
        state = state,
        toasts = toasts,
        on = remember(model, places, picker) {
            ImportsCallbacks(
                onBack = places.onBack,
                onOpen = { places.onImport(it.id) },
                onSource = { source ->
                    when (source.asks) {
                        ImportAsk.Username -> model.ask(source)

                        ImportAsk.OwnPage -> if (source == ImportSource.Cat) places.onCat() else places.onStremio()

                        ImportAsk.Export, ImportAsk.History -> {
                            model.picking(source)
                            orNoApp(model::noApp) { picker.launch(ANY_FILE) }
                        }
                    }
                },
                onUsername = model::account,
                onCloseUsername = { model.ask(null) },
                trakt = TraktCallbacks(
                    onConnect = { model.trakt(TraktStep.Connect) },
                    onImport = { model.trakt(TraktStep.Import) },
                    onDisconnect = { model.trakt(TraktStep.Disconnect) }
                )
            )
        },
        modifier = modifier,
        end = places.end
    )
}

/** Any type: Android's file apps call a CSV by many names, and what a file is the server reads from its inside. */
internal val ANY_FILE = arrayOf("*/*")

internal fun orNoApp(onNoApp: () -> Unit, open: () -> Unit) = try {
    open()
} catch (_: ActivityNotFoundException) {
    onNoApp()
}

/** Runs [work] again each time the page comes into view, and stops it when it goes. */
@Composable
internal fun WhileInView(vararg keys: Any?, work: suspend () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val now by rememberUpdatedState(work)
    LaunchedEffect(owner, *keys) { owner.repeatOnLifecycle(Lifecycle.State.STARTED) { now() } }
}

/** Opens what began, or says why it did not. */
@Composable
internal fun BegunEffect(
    begun: Flow<Begun>,
    toasts: SnackbarHostState,
    onImport: (UUID) -> Unit,
    onNoApp: () -> Unit = {}
) {
    val context = LocalContext.current
    val words = LocalResources.current
    val open by rememberUpdatedState(onImport)
    LaunchedEffect(begun, toasts, context, words) {
        begun.collect { came ->
            when (came) {
                is Begun.Import -> open(came.id)
                is Begun.Page -> orNoApp(onNoApp) { context.openTab(came.url.toUri()) }
                is Begun.Not -> launch { toasts.show(came.why.toast(words)) }
            }
        }
    }
}

/** Over the app, so what the page leads back to finds it as it was. */
private fun Context.openTab(page: Uri) = CustomTabsIntent
    .Builder()
    .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
    .build()
    .launchUrl(this, page)
