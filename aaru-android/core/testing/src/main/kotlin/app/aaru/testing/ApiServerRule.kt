package app.aaru.testing

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl
import org.junit.rules.ExternalResource

/** A stand-in for the `/v1` server on this machine: queue answers, then read what was asked. */
public class ApiServerRule : ExternalResource() {
    public val server: MockWebServer = MockWebServer()

    public val url: HttpUrl get() = server.url("/")

    override fun before(): Unit = server.start()

    override fun after(): Unit = server.close()

    public fun answer(code: Int, json: String = "") {
        server.enqueue(
            MockResponse
                .Builder()
                .code(code)
                .addHeader("Content-Type", "application/json")
                .body(json)
                .build()
        )
    }
}
