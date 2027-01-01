package app.aaru.feature.title

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** With real graphics, or a picture would not be one to read back. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SharedPictureTest {
    @Test
    fun `the picture is kept where the app it is shared with can read it`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pictures = SharedPicture(context, StandardTestDispatcher(testScheduler))
        val uri = checkNotNull(pictures.save(ImageBitmap(1080, 1350)))
        assertEquals("content://${context.packageName}.shared/shared/aaru.png", uri.toString())
        val read = context.contentResolver.openInputStream(uri).use(BitmapFactory::decodeStream)
        assertEquals(1080 to 1350, read.width to read.height)
        @Suppress("DEPRECATION")
        val sent = checkNotNull(shareSheet(uri, "Share my path").getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
        @Suppress("DEPRECATION")
        assertEquals(uri, sent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        assertEquals("image/png", sent.type)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, sent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
        assertNotNull(sent.clipData)
    }
}
