package app.aaru.feature.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.data.CallResult
import app.aaru.data.imports.StremioLinks
import app.aaru.data.imports.StremioPoll
import app.aaru.design.AaruSpace
import app.aaru.design.LoadFailed
import app.aaru.design.MainButton
import app.aaru.design.Muted
import app.aaru.design.QrCode
import app.aaru.shelf.failureWords
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

/** The code to approve, on [page] here or with [qr] on another device. */
internal data class StremioCode(val code: String, val page: String, val qr: String)

/** @property attempt counts the tries, so a new one begins watching anew. */
internal data class StremioState(
    val code: StremioCode? = null,
    val problem: CallResult.Failure? = null,
    val attempt: Int = 0
)

@HiltViewModel
internal class StremioViewModel @Inject constructor(
    private val links: StremioLinks,
    private val saved: SavedStateHandle
) : ViewModel() {
    /** Approving happens in the browser, and the app may be stopped for good meanwhile. The code outlives it. */
    private val held = MutableStateFlow(
        StremioState(saved.get<Array<String>>(CODE)?.let { (code, page, qr) -> StremioCode(code, page, qr) })
    )
    private val outcomes = Channel<Begun>(Channel.BUFFERED)

    val state: StateFlow<StremioState> = held.asStateFlow()
    val begun: Flow<Begun> = outcomes.receiveAsFlow()

    /** Asks for a code if there is none, and then whether it was approved, until it was or it ended. */
    suspend fun watch() {
        if (held.value.problem != null) return
        val code = held.value.code ?: ask() ?: return
        var answer = links.poll(code.code)
        while (answer == StremioPoll.Pending) {
            delay(PAUSE)
            answer = links.poll(code.code)
        }
        when (answer) {
            StremioPoll.Pending -> Unit

            is StremioPoll.Approved -> {
                saved.remove<Array<String>>(CODE)
                outcomes.send(Begun.Import(answer.job.id))
            }

            is StremioPoll.Ended -> fail(answer.why)
        }
    }

    private suspend fun ask(): StremioCode? = when (val answer = links.start()) {
        is CallResult.Done -> answer.value.run { StremioCode(code, link.toString(), qrcode.toString()) }.also { code ->
            saved[CODE] = arrayOf(code.code, code.page, code.qr)
            held.update { it.copy(code = code) }
        }

        is CallResult.Failure -> {
            fail(answer)
            null
        }
    }

    private fun fail(why: CallResult.Failure) {
        saved.remove<Array<String>>(CODE)
        held.update { it.copy(code = null, problem = why) }
    }

    fun retry() = held.update { StremioState(attempt = it.attempt + 1) }

    private companion object {
        const val CODE = "code"
        val PAUSE = 3.seconds
    }
}

/** Stremio history, by a code the user approves on stremio.com (IMP-016). */
@Composable
public fun StremioRoute(onBack: () -> Unit, onImport: (UUID) -> Unit, modifier: Modifier = Modifier) {
    val model = hiltViewModel<StremioViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    val browser = LocalUriHandler.current
    WhileInView(model, state.attempt) { model.watch() }
    BegunEffect(model.begun, toasts, onImport)
    StremioScreen(
        state = state,
        toasts = toasts,
        onBack = onBack,
        // A device without a browser still has the code and the picture.
        onApprove = { page -> runCatching { browser.openUri(page) } },
        onRetry = model::retry,
        modifier = modifier
    )
}

@Composable
internal fun StremioScreen(
    state: StremioState,
    toasts: SnackbarHostState,
    onBack: () -> Unit,
    onApprove: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) = ImportPage(stringResource(R.string.import_stremio_title), toasts, onBack, modifier) {
    Column(
        Modifier
            .widthIn(max = WIDEST)
            .verticalScroll(rememberScrollState())
            .padding(AaruSpace.large),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.large)
    ) {
        val code = state.code
        when {
            state.problem != null ->
                LoadFailed(stringResource(R.string.import_stremio_failed), failureWords(state.problem), onRetry)

            code == null -> Box(Modifier.fillMaxWidth().padding(AaruSpace.section), Alignment.Center) {
                CircularProgressIndicator()
            }

            else -> Code(code, onApprove)
        }
    }
}

@Composable
private fun Code(code: StremioCode, onApprove: (String) -> Unit) {
    val spoken = stringResource(R.string.import_stremio_code, code.code.toList().joinToString(" "))
    Text(stringResource(R.string.import_stremio_body), style = MaterialTheme.typography.bodyLarge)
    Text(
        code.code,
        Modifier
            .fillMaxWidth()
            .semantics { contentDescription = spoken },
        style = MaterialTheme.typography.displayMedium,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center
    )
    MainButton(stringResource(R.string.import_stremio_approve), { onApprove(code.page) })
    Muted(
        stringResource(R.string.import_stremio_waiting),
        Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    )
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)
    ) {
        QrCode(code.qr)
        Muted(stringResource(R.string.import_stremio_qr))
    }
}
