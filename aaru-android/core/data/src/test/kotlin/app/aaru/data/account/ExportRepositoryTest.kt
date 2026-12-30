package app.aaru.data.account

import android.net.Uri
import app.aaru.api.AaruClient
import app.aaru.data.CallResult
import app.aaru.testing.ApiServerRule
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ExportRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    private val context = RuntimeEnvironment.getApplication()
    private val exports by lazy {
        val http = AaruClient.http(server.url, { "t1" }, { })
        ExportRepository(AaruClient.exports(server.url, http), context, Dispatchers.Unconfined)
    }

    private fun answer(type: String, body: String, disposition: String? = null) = server.server.enqueue(
        MockResponse
            .Builder()
            .code(200)
            .addHeader("Content-Type", type)
            .apply { disposition?.let { addHeader("Content-Disposition", it) } }
            .body(body)
            .build()
    )

    private fun make(format: ExportFormat) = runBlocking { exports.make(format) }

    private fun made(format: ExportFormat) = (make(format) as CallResult.Done).value

    @Test
    fun `everything is kept as the server wrote it, with what this app does not know`() {
        val body = """{"exportedAt":"2026-12-30T00:00:00Z","library":[{"rating":8.5}],"later":{"a":[null]}}"""
        answer("application/json", body, """attachment; filename="aaru-export-2026-12-30.json"""")
        val file = made(ExportFormat.Everything)
        assertEquals("aaru-export-2026-12-30.json", file.name)
        assertEquals("application/json", file.type)
        assertEquals(body, file.bytes.decodeToString())
        assertEquals("/v1/me/export?format=json", server.server.takeRequest().target)
    }

    @Test
    fun `the library comes as a spreadsheet`() {
        answer("text/csv", "title,year\nDune,2021\n", "attachment")
        val file = made(ExportFormat.Library)
        assertEquals("a server that names no file", "aaru-library.csv", file.name)
        assertEquals("text/csv", file.type)
        assertEquals("title,year\nDune,2021\n", file.bytes.decodeToString())
        assertEquals("/v1/me/export?format=csv", server.server.takeRequest().target)
    }

    /** The server writes the listens while it reads them, so what fails half way was already a 200. */
    @Test
    fun `an export that ends early is not taken for a whole one`() {
        listOf("""{"library":[],"listens":[{"track":"A"},""", """{"library":[]""", "", """{"a":1}{"b":2}""").forEach {
            answer("application/json", it)
            assertEquals(it, CallResult.Refused(null), make(ExportFormat.Everything))
        }
    }

    @Test
    fun `an export that was not made says why`() {
        server.answer(429, """{"code":"rate_limited","message":"Try again in a minute."}""")
        assertEquals(CallResult.Refused("Try again in a minute."), make(ExportFormat.Everything))
        server.server.close()
        assertEquals(CallResult.Offline, make(ExportFormat.Library))
    }

    @Test
    fun `it is written where the user chose, whole`() {
        val place = Uri.parse("content://documents/1")
        val written = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(place, written)
        val file = ExportFile("a.csv", "text/csv", ByteArray(20_000) { it.toByte() })
        assertTrue(runBlocking { exports.save(file, place) })
        assertArrayEquals(file.bytes, written.toByteArray())
    }

    @Test
    fun `a place that takes no file says so`() {
        val full = Uri.parse("content://documents/2")
        val broken = object : OutputStream() {
            override fun write(byte: Int): Unit = throw IOException("full")
        }
        shadowOf(context.contentResolver).registerOutputStream(full, broken)
        assertFalse(runBlocking { exports.save(ExportFile("a.csv", "text/csv", byteArrayOf(1)), full) })
    }
}
