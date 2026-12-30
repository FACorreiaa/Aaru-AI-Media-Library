package app.aaru.navigation

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What a screen's view model holds is one user's. Signing out takes the shell away, and it with it. */
@RunWith(RobolectricTestRunner::class)
class ScreensForgetTest {
    @get:Rule
    val compose = createComposeRule()

    class Holds : ViewModel()

    @Test
    fun `the next session's screens start with nothing of the last one's`() {
        val signedIn = mutableStateOf(true)
        val seen = mutableSetOf<Holds>()
        compose.setContent {
            if (signedIn.value) {
                val stack = rememberNavBackStack(TabStart(AppTab.Calendar))
                NavDisplay(
                    rememberEntries(stack) {
                        entryProvider<NavKey> { entry<TabStart> { seen += viewModel { Holds() } } }
                    },
                    onBack = {}
                )
            }
        }
        compose.waitForIdle()
        signedIn.value = false
        compose.waitForIdle()
        signedIn.value = true
        compose.waitForIdle()
        assertEquals(2, seen.size)
    }

    /** The import pages have a stack of their own inside the first run's. */
    @Test
    fun `the next account's first run starts with nothing of the last one's, nor do the pages inside it`() {
        val pending = mutableStateOf(true)
        val flows = mutableSetOf<Holds>()
        val inside = mutableSetOf<Holds>()
        compose.setContent {
            if (pending.value) {
                val stack = rememberNavBackStack(FirstRunPage)
                NavDisplay(
                    rememberEntries(stack) {
                        entryProvider<NavKey> {
                            entry<FirstRunPage> {
                                flows += viewModel { Holds() }
                                val pages = rememberNavBackStack(ImportsPage)
                                NavDisplay(
                                    rememberEntries(pages) {
                                        entryProvider<NavKey> {
                                            entry<ImportsPage> { inside += viewModel { Holds() } }
                                        }
                                    },
                                    onBack = {}
                                )
                            }
                        }
                    },
                    onBack = {}
                )
            }
        }
        compose.waitForIdle()
        pending.value = false
        compose.waitForIdle()
        pending.value = true
        compose.waitForIdle()
        assertEquals(2, flows.size)
        assertEquals(2, inside.size)
    }
}
