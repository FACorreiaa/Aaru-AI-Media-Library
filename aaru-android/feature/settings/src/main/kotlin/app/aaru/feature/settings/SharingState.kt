package app.aaru.feature.settings

import app.aaru.api.generated.models.AISharing
import app.aaru.data.CallResult

/**
 * The switch for AI data sharing.
 *
 * @property answer null until the server has said.
 * @property saving what the switch was just set to, until the server has it.
 */
internal data class SharingState(
    val answer: AISharing.State? = null,
    val saving: Boolean? = null,
    val problem: SharingProblem? = null
) {
    val isOn: Boolean get() = saving ?: (answer == AISharing.State.allowed)

    /** Not before the answer is known: the switch would show a guess. */
    val canChange: Boolean get() = answer != null && saving == null
}

internal sealed interface SharingProblem {
    val why: CallResult.Failure

    data class NotRead(override val why: CallResult.Failure) : SharingProblem

    data class NotSaved(override val why: CallResult.Failure) : SharingProblem
}
