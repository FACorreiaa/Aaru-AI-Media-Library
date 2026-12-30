package app.aaru.feature.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.SwitchRow
import app.aaru.shelf.AiSharingDisclosure

/** AI data sharing (PRV-002): what the question in the first run says, with the switch. */
@Composable
public fun SharingRoute(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val model = hiltViewModel<SharingViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    LooksWhenOpened(model)
    SharingScreen(state, onBack, model::set, modifier)
}

/** Reads the answer each time the page comes to the front. */
@Composable
internal fun LooksWhenOpened(model: SharingViewModel) {
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(model, lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { model.look() } }
}

@Composable
internal fun SharingScreen(
    state: SharingState,
    onBack: () -> Unit,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) = SettingsPage(stringResource(R.string.ai_sharing), onBack, modifier) {
    AiSharingDisclosure(Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.small))
    SwitchRow(
        stringResource(R.string.ai_sharing),
        state.isOn,
        Modifier.padding(horizontal = AaruSpace.large),
        enabled = state.canChange,
        onChange = onChange
    )
    state.problem?.let {
        PageNote(whyNot(stringResource(it.words), it.why), color = AaruTheme.colors.danger, isNews = true)
    }
    PageNote(stringResource(R.string.ai_sharing_off_body))
}

private val SharingProblem.words: Int
    get() = when (this) {
        is SharingProblem.NotRead -> R.string.ai_sharing_not_read
        is SharingProblem.NotSaved -> R.string.ai_sharing_not_saved
    }
