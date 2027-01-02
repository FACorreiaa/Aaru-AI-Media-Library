package app.aaru.feature.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.data.account.ExportFile
import app.aaru.data.account.ExportFormat
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.SectionTitle

/**
 * The export, saved where the user says: everything as JSON, or the library as a spreadsheet. AI data
 * sharing, and the chats with Aaru.
 */
@Composable
public fun YourDataRoute(
    onBack: () -> Unit,
    onSharing: () -> Unit,
    onChats: () -> Unit,
    modifier: Modifier = Modifier
) {
    val model = hiltViewModel<ExportViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val saveAs = rememberLauncherForActivityResult(SaveAs, model::picked)
    LaunchedEffect(model, saveAs) {
        model.toSave.collect {
            try {
                saveAs.launch(it)
            } catch (_: ActivityNotFoundException) {
                model.noPlace()
            }
        }
    }
    val sharing = hiltViewModel<SharingViewModel>()
    val shares by sharing.state.collectAsStateWithLifecycle()
    LooksWhenOpened(sharing)
    val deleting = hiltViewModel<DeleteChatsViewModel>()
    val chats by deleting.state.collectAsStateWithLifecycle()
    val on = remember(model, deleting, onBack, onSharing, onChats) {
        YourDataCallbacks(onBack, model::make, onSharing, onChats, deleting::delete)
    }
    YourDataScreen(state, shares, on, modifier, chats)
}

/** The system's own page for where a file goes, with this file's name and type. */
private object SaveAs : ActivityResultContract<ExportFile, Uri?>() {
    override fun createIntent(context: Context, input: ExportFile): Intent =
        CreateDocument(input.type).createIntent(context, input.name)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        CreateDocument("*/*").parseResult(resultCode, intent)
}

@Composable
internal fun YourDataScreen(
    state: ExportState,
    sharing: SharingState,
    on: YourDataCallbacks,
    modifier: Modifier = Modifier,
    chats: DeleteChatsState = DeleteChatsState.Ready
) {
    SettingsPage(stringResource(R.string.your_data), on.onBack, modifier) {
        SectionTitle(
            stringResource(R.string.export),
            Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.small)
        )
        ExportFormat.entries.forEach { format ->
            DoesRow(
                stringResource(format.label),
                onClick = { on.onExport(format) },
                enabled = state.making == null || state.making == format,
                working = state.making == format
            )
        }
        when (val came = state.came) {
            null -> Unit

            Exported.Saved -> PageNote(stringResource(R.string.export_saved), isNews = true)

            is Exported.NotMade -> PageNote(
                whyNot(stringResource(R.string.export_not_made), came.why),
                color = AaruTheme.colors.danger,
                isNews = true
            )

            Exported.NotSaved -> PageNote(
                stringResource(R.string.export_not_saved),
                color = AaruTheme.colors.danger,
                isNews = true
            )
        }
        PageNote(stringResource(R.string.export_body))
        val answer = sharing.answer?.let { if (sharing.isOn) R.string.ai_sharing_on else R.string.ai_sharing_off }
        OpensRow(stringResource(R.string.ai_sharing), on.onSharing, value = answer?.let { stringResource(it) })
        PageNote(stringResource(R.string.ai_sharing_body))
        ChatsRows(chats, on.onChats, on.onDeleteChats)
    }
}

private val ExportFormat.label: Int
    get() = when (this) {
        ExportFormat.Everything -> R.string.export_everything
        ExportFormat.Library -> R.string.export_library
    }
