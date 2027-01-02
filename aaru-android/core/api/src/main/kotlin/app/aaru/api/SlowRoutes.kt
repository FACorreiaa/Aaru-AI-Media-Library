package app.aaru.api

import java.util.concurrent.TimeUnit
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

/**
 * Some answers take longer than OkHttp waits by itself. Imports are worked on in the background, but
 * not all of it: approving a large plan, matching what is left and reading a Stremio library are not.
 * Nor is gathering an account's export, or deleting it, or finding a first run's titles. Discover's lists
 * wait for their providers when the server has none kept, also for one that is down, and so do a title's
 * relation graph and tree. The server gives up on a request after 30 seconds, so by then its answer has come. A first
 * run's picks alone have two minutes there: up to 60 titles are looked up at their catalog's pace.
 * While Aaru answers a question, 15 seconds can pass between two signs of life. A spoken one is turned into words
 * on a server without a graphics card, which takes its time.
 */
internal object SlowRoutes : Interceptor {
    private const val WAIT_MILLIS = 45_000
    private const val PICKS_WAIT_MILLIS = 130_000

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val wait = request.wait ?: return chain.proceed(request)
        return chain
            .withReadTimeout(wait, TimeUnit.MILLISECONDS)
            .withWriteTimeout(wait, TimeUnit.MILLISECONDS)
            .proceed(request)
    }

    private val Request.wait: Int?
        get() {
            val path = url.encodedPath
            return when {
                path.endsWith("/v1/onboarding/picks") -> PICKS_WAIT_MILLIS

                path.contains("/v1/imports") ||
                    path.contains("/v1/onboarding/") ||
                    path.contains("/v1/discover") ||
                    path.contains("/relations") ||
                    path.endsWith("/tree") ||
                    (path.contains("/v1/chats/") && path.endsWith("/turns")) ||
                    path.endsWith("/v1/chats/transcribe") ||
                    path.endsWith("/attachments") ||
                    path.endsWith("/v1/me/export") ||
                    (method == "DELETE" && path.endsWith("/v1/me")) -> WAIT_MILLIS

                else -> null
            }
        }
}
