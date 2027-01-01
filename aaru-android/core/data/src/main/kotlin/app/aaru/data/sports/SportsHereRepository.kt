package app.aaru.data.sports

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.SportSettings
import app.aaru.api.generated.models.SportSettingsInput
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.library.ShelfWrites
import app.aaru.data.session.SessionScoped
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Singleton
internal class SportsHereRepository @Inject constructor(private val api: DefaultApi, private val writes: ShelfWrites) :
    SportsHere,
    SessionScoped {
    private val held = MutableStateFlow<SportSettings?>(null)
    override val setting: StateFlow<SportSettings?> = held.asStateFlow()

    /** Counts what made an answer still on its way wrong: a country saved, or a sign-out. */
    private var changes = 0

    override suspend fun look(): CallResult<Unit> {
        val before = synchronized(held) { changes }
        return call({ api.getSportSettings() }) { it.body() }.keep(before)
    }

    override suspend fun watchIn(country: String?): CallResult<Unit> = writes.outlivingTheScreen {
        val before = synchronized(held) { ++changes }
        call({ api.saveSportSettings(SportSettingsInput(country)) }) { it.body() }.keep(before)
    }

    override fun reset() {
        synchronized(held) {
            changes++
            held.value = null
        }
    }

    private fun CallResult<SportSettings>.keep(asked: Int): CallResult<Unit> = when (this) {
        is CallResult.Failure -> this

        is CallResult.Done -> {
            synchronized(held) { if (asked == changes) held.value = value }
            CallResult.Done(Unit)
        }
    }
}
