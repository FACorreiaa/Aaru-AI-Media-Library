package app.aaru.feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.data.CallResult
import app.aaru.data.account.ExportFile
import app.aaru.data.account.ExportFormat
import app.aaru.data.account.Exports
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** What came of the last export. */
internal sealed interface Exported {
    data object Saved : Exported

    data class NotMade(val why: CallResult.Failure) : Exported

    data object NotSaved : Exported
}

/** @property making the export under way, until it is saved or its place was not chosen. */
internal data class ExportState(val making: ExportFormat? = null, val came: Exported? = null)

@HiltViewModel
internal class ExportViewModel @Inject constructor(private val exports: Exports) : ViewModel() {
    private val held = MutableStateFlow(ExportState())
    private val made = Channel<ExportFile>(Channel.BUFFERED)
    private var file: ExportFile? = null

    val state: StateFlow<ExportState> = held.asStateFlow()

    /** Each file once, for the system to ask where it goes. The answer comes to [picked]. */
    val toSave: Flow<ExportFile> = made.receiveAsFlow()

    fun make(format: ExportFormat) {
        if (held.value.making != null) return
        held.value = ExportState(making = format)
        viewModelScope.launch {
            when (val answer = exports.make(format)) {
                is CallResult.Failure -> held.value = ExportState(came = Exported.NotMade(answer))

                is CallResult.Done -> {
                    file = answer.value
                    made.send(answer.value)
                }
            }
        }
    }

    /** Null when the user chose no place. */
    fun picked(place: Uri?) {
        val file = file
        this.file = null
        when {
            place == null -> held.value = ExportState()

            // The app was ended while the picker was open.
            file == null -> noPlace()

            else -> viewModelScope.launch {
                held.value = ExportState(came = if (exports.save(file, place)) Exported.Saved else Exported.NotSaved)
            }
        }
    }

    /** There is nothing on this device to choose a place with, or the file is gone. */
    fun noPlace() {
        file = null
        held.value = ExportState(came = Exported.NotSaved)
    }
}
