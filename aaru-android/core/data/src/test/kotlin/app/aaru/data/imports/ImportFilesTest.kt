package app.aaru.data.imports

import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ImportFilesTest {
    private val context = RuntimeEnvironment.getApplication()
    private val files = ContentFiles(context, Dispatchers.Unconfined)
    private val picked = Uri.parse("content://documents/1")

    private fun read(stream: InputStream, most: Int): PickedFile {
        shadowOf(context.contentResolver).registerInputStream(picked, stream)
        return runBlocking { files.read(picked, most) }
    }

    @Test
    fun `a file is read whole, up to the most there may be`() {
        val bytes = ByteArray(20_000) { it.toByte() }
        val read = read(ByteArrayInputStream(bytes), bytes.size) as PickedFile.Read
        assertArrayEquals(bytes, read.file.bytes)
        assertNull("a provider may not say its name", read.file.name)
        assertEquals(PickedFile.TooLarge, read(ByteArrayInputStream(bytes), bytes.size - 1))
    }

    @Test
    fun `a file that cannot be read says so`() {
        val broken = object : InputStream() {
            override fun read(): Int = throw IOException("gone")
        }
        assertEquals(PickedFile.Unreadable, read(broken, 10))
    }
}
