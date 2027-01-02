package app.aaru.feature.settings

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.aaru.design.AaruTheme
import app.aaru.design.TabBar
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The account button that every tab has (FLD-004). */
@RunWith(RobolectricTestRunner::class)
class AccountMenuTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()

    private fun choose(row: String) {
        compose.onNodeWithContentDescription("Your account").performClick()
        compose.onNodeWithText(row).performClick()
    }

    private fun open() = compose.setContent {
        AaruTheme { AccountMenu({ did += "settings" }, { did += "signed out" }) { TabBar("Tonight", "home") } }
    }

    @Test
    fun `it opens Settings`() {
        open()
        choose("Settings")
        assertEquals(listOf("settings"), did)
    }

    @Test
    fun `signing out asks first`() {
        open()
        choose("Sign out…")
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(emptyList<String>(), did)
        choose("Sign out…")
        compose.onNodeWithText("Sign out").performClick()
        assertEquals(listOf("signed out"), did)
    }

    @Test
    fun `a tab nobody signed in to has no account button`() {
        compose.setContent { AaruTheme { TabBar("Tonight", "home") } }
        compose.onNodeWithContentDescription("Your account").assertDoesNotExist()
    }
}
