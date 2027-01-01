package app.aaru.navigation

import androidx.compose.runtime.MutableState
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.feature.library.LibraryView
import app.aaru.rules.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Android closes the app behind another one, and the user comes back to it. */
@RunWith(RobolectricTestRunner::class)
class RestoreTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var asked: MutableState<LibraryView?>
    private lateinit var stack: NavBackStack<NavKey>

    private fun comeBack(before: () -> Unit) {
        val app = StateRestorationTester(compose)
        app.setContent {
            asked = rememberAsked()
            stack = rememberNavBackStack(TabStart(AppTab.Discover))
        }
        compose.runOnIdle(before)
        app.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
    }

    @Test
    fun `the library is still asked for its kind and status, and a kind's page is still open`() {
        val view = LibraryView(LibraryStatus.wishlist, MediaKind.Book)
        comeBack {
            asked.value = view
            stack.open(KindPage(MediaKind.Manga))
        }
        assertEquals(view, asked.value)
        assertEquals(listOf(TabStart(AppTab.Discover), KindPage(MediaKind.Manga)), stack.toList())
    }

    @Test
    fun `a status of every kind comes back as one`() {
        comeBack { asked.value = LibraryView(LibraryStatus.onHold) }
        assertEquals(LibraryView(LibraryStatus.onHold), asked.value)
    }

    @Test
    fun `nothing asked for stays nothing`() {
        comeBack { }
        assertNull(asked.value)
    }
}
