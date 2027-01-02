package app.aaru

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Which links the app takes from others, from the manifest all its modules make together. */
@RunWith(RobolectricTestRunner::class)
class LinkActivityTest {
    private val app = RuntimeEnvironment.getApplication()

    private fun view(uri: String) = Intent(Intent.ACTION_VIEW, Uri.parse(uri))

    private fun openers(uri: String): List<String> = app.packageManager
        .queryIntentActivities(
            view(uri).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(app.packageName),
            PackageManager.MATCH_DEFAULT_ONLY
        ).map { it.activityInfo.name.substringAfterLast('.') }

    @Test
    fun `invites, shares, titles and matches each have one way in`() {
        listOf("aaruapp.com", "www.aaruapp.com", "beta.aaruapp.com").forEach { host ->
            assertEquals(listOf("LinkActivity"), openers("https://$host/i/Ab3dE9"))
            assertEquals(listOf("LinkActivity"), openers("https://$host/s/Ab3dE9"))
        }
        assertEquals(listOf("LinkActivity"), openers("aaru://title/0f8fad5b-d9cb-469f-a165-70867728950e"))
        assertEquals(listOf("LinkActivity"), openers("aaru://sport/2052711"))
    }

    @Test
    fun `Trakt's return is still its own, and the rest of the site is the browser's`() {
        assertEquals(listOf("ReturnActivity"), openers("aaru://settings/trakt?trakt=connected"))
        listOf(
            "https://aaruapp.com/",
            "https://aaruapp.com/r/Ab3dE9",
            "https://example.org/i/Ab3dE9",
            "aaru://groups",
            "aaru://settings"
        ).forEach { assertEquals(it, emptyList<String>(), openers(it)) }
    }

    @Test
    fun `a link goes to the app that is open, with its address and nothing else`() {
        val link = view("https://aaruapp.com/i/Ab3dE9").putExtra("from", "another app")
        val activity = Robolectric.buildActivity(LinkActivity::class.java, link).create().get()
        val started = checkNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals(MainActivity::class.java.name, started.component?.className)
        assertEquals("https://aaruapp.com/i/Ab3dE9", started.dataString)
        assertNull(started.extras)
        val joins =
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        assertEquals(joins, started.flags and joins)
        assertTrue(activity.isFinishing)
    }
}
