package app.aaru.api

import app.aaru.api.generated.models.ImportJob
import app.aaru.testing.ApiServerRule
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ImportUploadsTest {
    @get:Rule
    val server = ApiServerRule()

    private val job =
        """{"id":"438868CD-F89D-45E0-BA48-51E3CE9543DC","source":"mal_xml","state":"queued","rowsTotal":6,
        "rowsMatched":0,"stats":{"created":0,"updated":0,"skipped":0,"unmatched":0},
        "createdAt":"2026-12-26T00:27:17Z","updatedAt":"2026-12-26T00:27:17Z"}"""

    @Test
    fun `a file goes up as it is, under its own type and name`(): Unit = runBlocking {
        server.answer(202, job)
        val bytes = byteArrayOf(0x1F, 0x8B.toByte(), 0, 1, 2, '"'.code.toByte())
        val uploads = AaruClient.uploads(server.url, AaruClient.http(server.url, { "t1" }, { }))
        val file = bytes.toRequestBody("application/xml".toMediaType())
        val answer = uploads.export("mal", "my list & more.xml.gz", file)
        assertEquals(ImportJob.State.queued, answer.body()?.state)
        val asked = server.server.takeRequest()
        assertEquals("/v1/imports/csv", asked.url.encodedPath)
        assertEquals("mal", asked.url.queryParameter("source"))
        assertEquals("my list & more.xml.gz", asked.url.queryParameter("filename"))
        assertEquals("application/xml", asked.headers["Content-Type"])
        assertEquals("Bearer t1", asked.headers["Authorization"])
        assertArrayEquals(bytes, asked.body?.toByteArray())
    }

    @Test
    fun `only what the server works on for long is waited for that long`() {
        val waits = mutableListOf<Int>()
        val http = AaruClient.http(server.url, { null }, { }).newBuilder().addInterceptor { chain ->
            waits += chain.readTimeoutMillis()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("".toResponseBody()).build()
        }.build()
        val usual = OkHttpClient().readTimeoutMillis
        val asked = listOf(
            Request(server.url.resolve("v1/imports/1/apply")!!) to 45_000,
            Request(server.url.resolve("v1/me/export?format=csv")!!) to 45_000,
            Request(server.url.resolve("v1/me")!!, method = "DELETE") to 45_000,
            Request(server.url.resolve("v1/onboarding/picks")!!) to 130_000,
            Request(server.url.resolve("v1/onboarding/rows?kind=film")!!) to 45_000,
            Request(server.url.resolve("v1/onboarding/related")!!) to 45_000,
            Request(server.url.resolve("v1/discover")!!) to 45_000,
            Request(server.url.resolve("v1/titles/t1/relations?order=story")!!) to 45_000,
            Request(server.url.resolve("v1/titles/t1/tree?cast=true")!!) to 45_000,
            Request(server.url.resolve("v1/discover/season?kind=anime")!!) to 45_000,
            Request(server.url.resolve("v1/chats/c1/turns")!!) to 45_000,
            Request(server.url.resolve("v1/chats/transcribe")!!) to 45_000,
            Request(server.url.resolve("v1/chats/c1/attachments?filename=a.csv")!!) to 45_000,
            Request(server.url.resolve("v1/chats")!!) to usual,
            Request(server.url.resolve("v1/me/onboarding")!!) to usual,
            Request(server.url.resolve("v1/me")!!) to usual,
            Request(server.url.resolve("v1/library/sync")!!) to usual
        )
        asked.forEach { (request) -> http.newCall(request).execute().close() }
        assertEquals(asked.map { it.second }, waits)
    }
}
