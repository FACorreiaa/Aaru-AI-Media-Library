package app.aaru.feature.settings

import app.aaru.api.generated.models.AISharing
import app.aaru.data.CallResult
import app.aaru.data.firstrun.AiSharing
import app.aaru.data.firstrun.Standing
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** The server says [elsewhere] when it is asked, unless [failure] is in the way. An answer waits for [gate]. */
internal class FakeSharing(known: AISharing.State?) : AiSharing {
    override val standing = MutableStateFlow(Standing(sharing = known))
    val answers = mutableListOf<Boolean>()
    var elsewhere = known
    var failure: CallResult.Failure? = null
    var gate = CompletableDeferred(Unit)

    override suspend fun look(): CallResult<Unit> = failure ?: done(elsewhere)

    override suspend fun answer(allowed: Boolean): CallResult<Unit> {
        answers += allowed
        gate.await()
        return failure ?: done(if (allowed) AISharing.State.allowed else AISharing.State.declined)
    }

    private fun done(state: AISharing.State?): CallResult<Unit> {
        standing.update { it.copy(sharing = state) }
        return CallResult.Done(Unit)
    }

    override fun refused() = error("not here")
}
