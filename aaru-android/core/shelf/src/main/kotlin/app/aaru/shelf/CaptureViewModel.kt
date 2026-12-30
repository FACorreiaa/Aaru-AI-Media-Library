package app.aaru.shelf

import android.net.Uri
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.AISharing
import app.aaru.data.CallResult
import app.aaru.data.firstrun.AiSharing
import app.aaru.data.imports.CaptureAnswer
import app.aaru.data.imports.CapturePictures
import app.aaru.data.imports.Captures
import app.aaru.data.imports.PickedPicture
import app.aaru.rules.Capture
import app.aaru.rules.captureOf
import app.aaru.rules.goesToModel
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The composer (AG-006). What was typed or picked stays until the server has it. */
@HiltViewModel
public class CaptureViewModel @Inject constructor(
    private val captures: Captures,
    private val pictures: CapturePictures,
    private val sharing: AiSharing
) : ViewModel() {
    public val words: TextFieldState = TextFieldState()

    private val held = MutableStateFlow(CaptureState())
    public val state: StateFlow<CaptureState> = held.asStateFlow()

    /** Whether what waits for the answer about AI sharing is to be read for books only. */
    private var books = false

    private val begun = Channel<UUID>(Channel.CONFLATED)

    /** The import a capture became, once each, to open. */
    public val started: Flow<UUID> = begun.receiveAsFlow()

    /** Takes them in order, up to the first that cannot be. */
    public fun add(picked: List<Uri>) {
        if (picked.isEmpty() || held.value.busy) return
        held.update { it.copy(reading = true, problem = null) }
        viewModelScope.launch {
            val problem = picked.firstNotNullOfOrNull { take(pictures.read(it)) }
            held.update { it.copy(reading = false, problem = problem) }
        }
    }

    private fun take(picture: PickedPicture): CaptureProblem? = when (picture) {
        is PickedPicture.Read -> {
            val fits = picture.jpegs.size <= held.value.room
            if (fits) held.update { it.copy(pictures = it.pictures + picture.jpegs) }
            CaptureProblem.TooLong.takeUnless { fits }
        }

        PickedPicture.TooLong -> CaptureProblem.TooLong

        PickedPicture.Unreadable -> CaptureProblem.Unreadable
    }

    public fun remove(at: Int): Unit = held.update {
        it.copy(
            pictures = it.pictures.filterIndexed { index, _ ->
                index !=
                    at
            }
        )
    }

    /** With [booksOnly] the server reads nothing else (BOOK-001). */
    public fun send(booksOnly: Boolean = false) {
        books = booksOnly
        val now = held.value
        val capture = if (now.pictures.isEmpty()) captureOf(words.text.toString()) else Capture.Pictures(now.pictures)
        if (capture == null || now.busy) return
        if (capture.goesToModel && sharing.standing.value.sharing in UNANSWERED) return ask()
        held.update { it.copy(sending = true, problem = null) }
        viewModelScope.launch {
            val answer = captures.send(capture, booksOnly)
            held.update { it.copy(sending = false) }
            when (answer) {
                is CallResult.Failure -> held.update { it.copy(problem = CaptureProblem.NotSent(answer)) }
                is CallResult.Done -> took(answer.value)
            }
        }
    }

    private fun took(answer: CaptureAnswer) = when (answer) {
        is CaptureAnswer.Started -> {
            words.clearText()
            held.update { it.copy(pictures = emptyList()) }
            begun.trySend(answer.job.id)
            Unit
        }

        CaptureAnswer.SharingNeeded -> {
            sharing.refused()
            ask()
        }
    }

    private fun ask() = held.update { it.copy(asking = SharingAsk()) }

    /** A yes, and what waited for it goes on once the server has it. */
    public fun allow() {
        if (held.value.asking?.answering != false) return
        held.update { it.copy(asking = SharingAsk(answering = true)) }
        viewModelScope.launch {
            val answer = sharing.answer(true)
            held.update { it.copy(asking = (answer as? CallResult.Failure)?.let { why -> SharingAsk(problem = why) }) }
            if (answer is CallResult.Done) send(books)
        }
    }

    public fun notNow(): Unit = held.update { it.copy(asking = null) }

    private companion object {
        /** Not known yet is neither: the server says. */
        val UNANSWERED = setOf(AISharing.State.unanswered, AISharing.State.declined)
    }
}
