package app.aaru.feature.assistant

import app.aaru.api.generated.models.ChatHint
import app.aaru.data.voice.Voice
import app.aaru.data.voice.VoiceState
import kotlinx.coroutines.flow.MutableStateFlow

/** Writes what it is told in [did], which a test may share with the assistant. */
internal class FakeVoice(val did: MutableList<String> = mutableListOf()) : Voice {
    override val state = MutableStateFlow(VoiceState())
    override val level = MutableStateFlow(0f)
    override val isMuted = MutableStateFlow(false)
    override var hasMicrophone = true

    override fun listen(hint: ChatHint?) {
        did += "listen ${hint?.screen}"
    }

    override fun finish() {
        did += "finish"
    }

    override fun cancel() {
        did += "cancel"
    }

    override fun leave() {
        did += "leave"
    }

    override suspend fun setMuted(muted: Boolean) {
        isMuted.value = muted
    }
}
