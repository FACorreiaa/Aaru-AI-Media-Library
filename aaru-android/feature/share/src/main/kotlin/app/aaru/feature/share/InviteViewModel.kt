package app.aaru.feature.share

import androidx.compose.foundation.text.input.TextFieldState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.InvitePreview
import app.aaru.api.generated.models.InviteRedemption
import app.aaru.data.CallResult
import app.aaru.data.links.LinkAnswer
import app.aaru.data.links.OpenedLinks
import app.aaru.rules.Handle
import app.aaru.rules.ShareLoadFailure
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why the invite was not accepted. */
internal sealed interface InviteProblem {
    data object NoHandle : InviteProblem

    data object BadHandle : InviteProblem

    data class NotSaved(val why: CallResult.Failure) : InviteProblem
}

/**
 * A friend's invite.
 *
 * @property failed why there is nothing to show.
 * @property needsHandle the user has no name yet that the sender would know them by.
 * @property accepted what came of it.
 */
internal data class InviteState(
    val preview: InvitePreview? = null,
    val failed: ShareLoadFailure? = null,
    val needsHandle: Boolean = false,
    val addTitle: Boolean = true,
    val working: Boolean = false,
    val problem: InviteProblem? = null,
    val accepted: InviteRedemption? = null
)

@HiltViewModel(assistedFactory = InviteViewModel.Factory::class)
internal class InviteViewModel @AssistedInject constructor(
    @Assisted private val code: String,
    private val links: OpenedLinks
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(code: String): InviteViewModel
    }

    private val held = MutableStateFlow(InviteState())
    val state: StateFlow<InviteState> = held.asStateFlow()

    /** What is typed for a handle. Here, because a sheet forgets its own text when the phone is turned. */
    val handle = TextFieldState()

    init {
        load()
    }

    fun load() {
        held.update { it.copy(failed = null) }
        viewModelScope.launch {
            val named = async { links.hasHandle() }
            val invite = links.invite(code)
            val hasHandle = named.await()
            held.update {
                when {
                    invite is LinkAnswer.NotFound ->
                        it.copy(failed = ShareLoadFailure.after(invite.status, showingContent = false))

                    invite is LinkAnswer.Found && hasHandle is CallResult.Done ->
                        it.copy(preview = invite.value, needsHandle = !hasHandle.value)

                    else -> it.copy(failed = ShareLoadFailure.Retry)
                }
            }
        }
    }

    fun addsTitle(add: Boolean) = held.update { it.copy(addTitle = add) }

    /** What is typed for a [handle] counts only when the user has none. */
    fun accept() {
        val now = held.value
        if (now.working) return
        val typed = handle.text.toString()
        val problem = if (now.needsHandle) problemOf(typed) else null
        held.update { it.copy(working = problem == null, problem = problem) }
        if (problem != null) return
        viewModelScope.launch {
            val claimed = if (now.needsHandle) links.claimHandle(typed) else CallResult.Done(Unit)
            if (claimed is CallResult.Failure) {
                held.update { it.copy(working = false, problem = InviteProblem.NotSaved(claimed)) }
            } else {
                held.update { it.copy(needsHandle = false) }
                redeem(addTitle = now.addTitle && now.preview?.title != null)
            }
        }
    }

    private suspend fun redeem(addTitle: Boolean) {
        val answer = links.accept(code, addTitle)
        held.update {
            when (answer) {
                is CallResult.Done -> it.copy(working = false, accepted = answer.value)
                is CallResult.Failure -> it.copy(working = false, problem = InviteProblem.NotSaved(answer))
            }
        }
    }

    private fun problemOf(handle: String): InviteProblem? = when {
        Handle.normalized(handle).isEmpty() -> InviteProblem.NoHandle
        !Handle.isWellFormed(handle) -> InviteProblem.BadHandle
        else -> null
    }
}
