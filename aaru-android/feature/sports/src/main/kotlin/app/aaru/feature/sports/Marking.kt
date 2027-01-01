package app.aaru.feature.sports

import app.aaru.data.CallResult
import app.aaru.data.sports.MarksMade
import app.aaru.data.sports.SportMarks
import app.aaru.rules.SportRef
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow

/** One screen's follows and stars, and what became of them. */
internal class Marking @Inject constructor(private val marks: SportMarks) {
    private val failures = Channel<CallResult.Failure>(Channel.CONFLATED)

    val made: StateFlow<MarksMade> = marks.made

    /** Each one that was not saved. */
    val problems: Flow<CallResult.Failure> = failures.receiveAsFlow()

    suspend fun follow(whom: SportRef, follow: Boolean) = tell(marks.follow(whom, follow))

    suspend fun star(event: String, star: Boolean) = tell(marks.star(event, star))

    private fun tell(result: CallResult<Unit>) {
        if (result is CallResult.Failure) failures.trySend(result)
    }
}
