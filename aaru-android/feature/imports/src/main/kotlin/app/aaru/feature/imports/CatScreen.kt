package app.aaru.feature.imports

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.aaru.data.imports.ImportFiles
import app.aaru.data.imports.ImportStart
import app.aaru.data.imports.Imports
import app.aaru.data.imports.PickedFile
import app.aaru.design.AaruSpace
import app.aaru.design.MainButton
import app.aaru.design.OutlineButton
import app.aaru.rules.ImportSource
import app.aaru.shelf.R as Shelf
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** The three ways CAT's shows come in. */
internal enum class CatWay { Link, Shows, File }

@HiltViewModel
internal class CatViewModel @Inject constructor(private val imports: Imports, private val files: ImportFiles) :
    ViewModel() {
    private val way = MutableStateFlow<CatWay?>(null)
    private val outcomes = Channel<Begun>(Channel.BUFFERED)

    /** The way that is on its way. */
    val starting: StateFlow<CatWay?> = way.asStateFlow()
    val begun: Flow<Begun> = outcomes.receiveAsFlow()

    fun link(url: String) = one(CatWay.Link) { imports.start(ImportStart.CatLink(url.trim())).begun() }

    fun shows(text: String) =
        one(CatWay.Shows) { imports.start(ImportStart.CatShows(text.encodeToByteArray())).begun() }

    fun picked(file: Uri?) {
        if (file == null) return
        one(CatWay.File) {
            val read = files.read(file, ImportSource.Cat.mostBytes)
            if (read is PickedFile.Read) {
                imports.start(ImportStart.CatShows(read.file.bytes)).begun()
            } else {
                Begun.Not(checkNotNull(read.problem(ImportSource.Cat)))
            }
        }
    }

    fun noApp() {
        outcomes.trySend(Begun.Not(NotBegun.NoApp))
    }

    private fun one(which: CatWay, work: suspend () -> Begun) {
        if (!way.compareAndSet(null, which)) return
        viewModelScope.launch {
            val came = work()
            way.value = null
            outcomes.send(came)
        }
    }
}

/** Pogdesign CAT: its calendar by link or file, or the shows by name. */
@Composable
public fun CatRoute(onBack: () -> Unit, onImport: (UUID) -> Unit, modifier: Modifier = Modifier) {
    val model = hiltViewModel<CatViewModel>()
    val starting by model.starting.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), model::picked)
    BegunEffect(model.begun, toasts, onImport)
    CatScreen(
        starting = starting,
        toasts = toasts,
        on = remember(model, picker, onBack) {
            CatCallbacks(onBack, model::link, model::shows) {
                orNoApp(model::noApp) { picker.launch(ANY_FILE) }
            }
        },
        modifier = modifier
    )
}

internal class CatCallbacks(
    val onBack: () -> Unit = {},
    val onLink: (String) -> Unit = {},
    val onShows: (String) -> Unit = {},
    val onFile: () -> Unit = {}
)

@Composable
internal fun CatScreen(
    starting: CatWay?,
    toasts: SnackbarHostState,
    on: CatCallbacks,
    modifier: Modifier = Modifier,
    link: TextFieldState = rememberTextFieldState(),
    shows: TextFieldState = rememberTextFieldState()
) = ImportPage(stringResource(Shelf.string.import_source_cat), toasts, on.onBack, modifier) {
    Column(
        Modifier
            .widthIn(max = WIDEST)
            .verticalScroll(rememberScrollState())
            .padding(AaruSpace.large),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)
    ) {
        Note(stringResource(R.string.import_cat_note))
        OutlinedTextField(
            state = link,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.import_cat_link)) },
            placeholder = { Text(LINK_EXAMPLE) },
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go
            ),
            onKeyboardAction = { if (link.text.isNotBlank()) on.onLink(link.text.toString()) }
        )
        MainButton(
            stringResource(R.string.import_cat_link_start),
            { on.onLink(link.text.toString()) },
            enabled = starting == null && link.text.isNotBlank(),
            working = starting == CatWay.Link
        )
        Note(stringResource(R.string.import_cat_link_note))
        OutlinedTextField(
            state = shows,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = AaruSpace.large),
            label = { Text(stringResource(R.string.import_cat_shows)) },
            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 5, maxHeightInLines = 12)
        )
        OutlineButton(
            stringResource(R.string.import_cat_shows_start),
            { on.onShows(shows.text.toString()) },
            enabled = starting == null && shows.text.isNotBlank(),
            working = starting == CatWay.Shows
        )
        OutlineButton(
            stringResource(R.string.import_cat_file),
            on.onFile,
            Modifier.padding(top = AaruSpace.large),
            enabled = starting == null,
            working = starting == CatWay.File
        )
    }
}

/** How such a link begins. The rest is the user's own. */
private const val LINK_EXAMPLE = "https://www.pogdesign.co.uk/cat/download_ics/…"
