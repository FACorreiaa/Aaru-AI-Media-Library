package app.aaru.feature.home

import android.net.Uri
import app.aaru.api.generated.models.AISharing
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.ImportStats
import app.aaru.data.CallResult
import app.aaru.data.firstrun.AiSharing
import app.aaru.data.firstrun.Standing
import app.aaru.data.imports.CaptureAnswer
import app.aaru.data.imports.CapturePictures
import app.aaru.data.imports.Captures
import app.aaru.data.imports.PickedPicture
import app.aaru.rules.Capture
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal class FakeCaptures : Captures {
    val sent = mutableListOf<Capture>()
    val books = mutableListOf<Boolean>()
    var answer: CallResult<CaptureAnswer> = CallResult.Done(CaptureAnswer.Started(capture()))
    var held: CompletableDeferred<Unit>? = null

    override suspend fun send(capture: Capture, booksOnly: Boolean): CallResult<CaptureAnswer> {
        sent += capture
        books += booksOnly
        held?.await()
        return answer
    }
}

/** Each picture is as many pieces as its address says, "long" or "broken". */
internal class FakePictures : CapturePictures {
    override suspend fun read(picked: Uri): PickedPicture = when (val name = picked.lastPathSegment) {
        "long" -> PickedPicture.TooLong
        "broken" -> PickedPicture.Unreadable
        else -> PickedPicture.Read(List(checkNotNull(name).toInt()) { ByteArray(1) })
    }
}

internal class FakeSharing(state: AISharing.State?) : AiSharing {
    override val standing = MutableStateFlow(Standing(sharing = state))
    var answer: CallResult<Unit> = CallResult.Done(Unit)
    val answers = mutableListOf<Boolean>()

    override suspend fun look(): CallResult<Unit> = error("not from Home")

    override suspend fun answer(allowed: Boolean): CallResult<Unit> {
        answers += allowed
        if (answer is CallResult.Done) {
            standing.update {
                it.copy(sharing = if (allowed) AISharing.State.allowed else AISharing.State.declined)
            }
        }
        return answer
    }

    override fun refused() = standing.update { it.copy(sharing = AISharing.State.unanswered) }
}

private val at = OffsetDateTime.parse("2026-12-24T19:00:00Z")

internal fun capture(
    state: ImportJob.State = ImportJob.State.queued,
    stats: ImportStats = ImportStats(0, 0, 0, 0),
    number: Long = 1,
    created: OffsetDateTime = at
) = ImportJob(UUID(8, number), ImportJob.Source.capture, state, stats, created, created, rowsTotal = 0, rowsMatched = 0)

internal val found = capture(ImportJob.State.planned, ImportStats(5, 2, 0, 2))
