package app.aaru

import android.Manifest.permission.RECORD_AUDIO
import android.content.pm.FeatureInfo
import android.content.pm.PackageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** What the app asks of a phone, from the manifest all its modules make together. */
@RunWith(RobolectricTestRunner::class)
class PermissionsTest {
    private val app = RuntimeEnvironment.getApplication().run {
        packageManager.getPackageInfo(
            packageName,
            PackageManager.GET_PERMISSIONS or PackageManager.GET_CONFIGURATIONS
        )
    }

    @Test
    fun `it can ask for the microphone, and a device without one may still have the app`() {
        assertTrue(RECORD_AUDIO in app.requestedPermissions.orEmpty())
        val microphone = app.reqFeatures.orEmpty().single { it.name == PackageManager.FEATURE_MICROPHONE }
        assertEquals(0, microphone.flags and FeatureInfo.FLAG_REQUIRED)
    }
}
