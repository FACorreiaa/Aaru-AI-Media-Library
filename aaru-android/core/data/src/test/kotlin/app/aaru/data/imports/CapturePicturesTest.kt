package app.aaru.data.imports

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Android's own decoder and encoder, which its older images here do not have. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CapturePicturesTest {
    private val context = RuntimeEnvironment.getApplication()
    private val pictures = DecodedPictures(context, Dispatchers.Unconfined)
    private val picked = Uri.parse("content://pictures/1")

    private fun read(bytes: ByteArray): PickedPicture {
        shadowOf(context.contentResolver).registerInputStreamSupplier(picked) { bytes.inputStream() }
        return runBlocking { pictures.read(picked) }
    }

    /** Red above, blue below. */
    private fun picture(width: Int, height: Int, format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.BLUE)
        bitmap.setPixels(IntArray(width * (height / 2)) { Color.RED }, 0, width, 0, 0, width, height / 2)
        return ByteArrayOutputStream().also { bitmap.compress(format, 100, it) }.toByteArray()
    }

    private fun PickedPicture.sizes() = (this as PickedPicture.Read).jpegs.map {
        assertEquals("a JPEG", listOf(0xFF, 0xD8), it.take(2).map { byte -> byte.toInt() and 0xFF })
        val bitmap = BitmapFactory.decodeByteArray(it, 0, it.size)
        bitmap.width to bitmap.height
    }

    @Test
    fun `a picture is shrunk to what the model looks at, and a small one is left at its size`() {
        assertEquals(listOf(1_568 to 1_176), read(picture(2_000, 1_500)).sizes())
        assertEquals(listOf(300 to 400), read(picture(300, 400)).sizes())
    }

    @Test
    fun `a tall screenshot is cut in pieces, from the top down`() {
        val read = read(picture(400, 2_000))
        assertEquals(listOf(400 to 880, 400 to 880, 400 to 416), read.sizes())
        val (first, last) = (read as PickedPicture.Read).jpegs.run { first() to last() }.toList().map {
            BitmapFactory.decodeByteArray(it, 0, it.size).getPixel(200, 200)
        }
        assertTrue(Color.red(first) > 200 && Color.blue(first) < 60)
        assertTrue(Color.blue(last) > 200 && Color.red(last) < 60)
    }

    @Test
    fun `a large screenshot is shrunk by its pieces, not whole`() {
        val sizes = read(picture(1_080, 5_400)).sizes()
        assertEquals(3, sizes.size)
        assertTrue("$sizes", sizes.all { (width, height) -> width in 700..715 && height <= 1_568 })
    }

    @Test
    fun `one longer than five pieces is too long, and what is no picture is unreadable`() {
        assertEquals(PickedPicture.TooLong, read(picture(100, 1_300)))
        assertEquals(PickedPicture.Unreadable, read("not a picture".toByteArray()))
    }
}
