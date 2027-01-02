package app.aaru.feature.share

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.aaru.api.generated.models.InviteRedemption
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
class LinkScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun capture(name: String, content: @Composable () -> Unit) {
        compose.setContent { AaruTheme { Surface { SheetPage(content) } } }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private fun share(name: String, state: ShareState) =
        capture("share-$name") { SharePage("Ab3dE9", state, SharedFaces(), ShareCallbacks()) }

    private fun invite(name: String, state: InviteState) =
        capture("invite-$name") { InvitePage(state, TextFieldState(), InviteCallbacks()) }

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `phone, light, a friend's share`() = share("friend-light", ShareState(signedIn = true, sharedByAna))

    @Test
    @Config(qualifiers = "w360dp-h1400dp-night-420dpi", fontScale = 2f)
    fun `small phone, dark, signed out, text at 200 percent`() =
        share("signed-out-small-dark-large-text", ShareState(signedIn = false, sharedTitle))

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `phone, dark, an invite`() = invite("phone-dark", InviteState(invitation))

    @Test
    @Config(qualifiers = "w360dp-h1600dp-notnight-420dpi", fontScale = 2f)
    fun `small phone, a handle to choose, text at 200 percent`() = invite(
        "handle-small-light-large-text",
        InviteState(invitation, needsHandle = true, problem = InviteProblem.BadHandle)
    )

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `phone, light, accepted`() =
        invite("accepted-light", InviteState(invitation, accepted = InviteRedemption(ana, titleAdded = true)))

    @Test
    @Config(qualifiers = "w1280dp-h900dp-land-notnight-mdpi")
    fun `tablet, light, an invite`() = invite("tablet-light", InviteState(invitation))
}
