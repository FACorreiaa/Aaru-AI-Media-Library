package app.aaru.feature.discover

import app.aaru.api.generated.models.SportSettings
import app.aaru.data.CallResult
import app.aaru.data.sports.SportsHere
import app.aaru.testing.MainDispatcherRule
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SportsHereViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private class Here(val has: Boolean) : SportsHere {
        var looks = 0
        override val setting = MutableStateFlow<SportSettings?>(null)

        override suspend fun look(): CallResult<Unit> {
            looks++
            setting.value = SportSettings(has)
            return CallResult.Done(Unit)
        }

        override suspend fun watchIn(country: String?) = CallResult.Done(Unit)
    }

    @Test
    fun `Sports is offered once the server has said it has them`() {
        val here = Here(has = true)
        val model = SportsHereViewModel(here)
        assertFalse(model.hasSports.value)
        model.look()
        assertTrue(model.hasSports.value)
        model.look()
        assertEquals("what is known is not asked again", 1, here.looks)
    }

    @Test
    fun `a server without Sports does not offer them`() {
        val model = SportsHereViewModel(Here(has = false))
        model.look()
        assertFalse(model.hasSports.value)
    }
}
