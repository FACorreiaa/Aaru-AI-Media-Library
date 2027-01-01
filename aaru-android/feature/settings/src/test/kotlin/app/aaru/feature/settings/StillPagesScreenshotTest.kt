package app.aaru.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.aaru.api.generated.models.AISharing
import app.aaru.data.CallResult
import app.aaru.data.account.ExportFormat
import app.aaru.design.AaruTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
class StillPagesScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val shared = SharingState(AISharing.State.allowed)

    /** The page comes after an empty first frame. With nothing on it that moves, it was at times a blank picture. */
    private fun capture(name: String, screen: @Composable () -> Unit) {
        var opened by mutableStateOf(false)
        compose.setContent { AaruTheme { if (opened) screen() } }
        compose.waitForIdle()
        opened = true
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test
    fun `account, light`() =
        capture("account-light") { AccountScreen(AccountState(others = OtherDevices.SignedOut), AccountCallbacks()) }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi", fontScale = 2f)
    fun `account, dark, text at 200 percent`() = capture("account-dark-large-text") {
        AccountScreen(AccountState(others = OtherDevices.Failed(CallResult.Offline)), AccountCallbacks())
    }

    @Test
    fun `delete account, light`() = capture("delete-account-light") {
        DeleteAccountScreen(DeleteAccountState.SignInAgain, DeleteAccountCallbacks())
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi", fontScale = 2f)
    fun `delete account, dark, text at 200 percent`() = capture("delete-account-dark-large-text") {
        DeleteAccountScreen(DeleteAccountState.Failed(CallResult.Offline), DeleteAccountCallbacks())
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-mdpi")
    fun `delete account on a tablet`() = capture("delete-account-tablet-dark") {
        DeleteAccountScreen(DeleteAccountState.Deleting, DeleteAccountCallbacks())
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-mdpi")
    fun `account on a tablet`() =
        capture("account-tablet-dark") { AccountScreen(AccountState(signingOut = true), AccountCallbacks()) }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-mdpi")
    fun `your data on a tablet`() = capture("your-data-tablet-dark") {
        YourDataScreen(ExportState(came = Exported.NotMade(CallResult.Offline)), shared, YourDataCallbacks())
    }

    @Test
    fun `your data, light`() =
        capture("your-data-light") { YourDataScreen(ExportState(came = Exported.Saved), shared, YourDataCallbacks()) }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi", fontScale = 2f)
    fun `your data, dark, text at 200 percent`() = capture("your-data-dark-large-text") {
        YourDataScreen(ExportState(making = ExportFormat.Everything), shared, YourDataCallbacks())
    }

    @Test
    @Config(qualifiers = "w411dp-h1100dp-notnight-420dpi")
    fun `AI data sharing, light`() = capture("sharing-light") { SharingScreen(shared, {}, {}) }

    @Test
    @Config(qualifiers = "w411dp-h2300dp-night-420dpi", fontScale = 2f)
    fun `AI data sharing not saved, dark, text at 200 percent`() = capture("sharing-dark-large-text") {
        val problem = SharingProblem.NotSaved(CallResult.Offline)
        SharingScreen(SharingState(AISharing.State.declined, problem = problem), {}, {})
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-mdpi")
    fun `AI data sharing on a tablet`() =
        capture("sharing-tablet-dark") { SharingScreen(shared.copy(saving = false), {}, {}) }

    @Test
    fun `settings, light`() = capture("settings-light") { SettingsScreen(SettingsPlaces()) }
}
