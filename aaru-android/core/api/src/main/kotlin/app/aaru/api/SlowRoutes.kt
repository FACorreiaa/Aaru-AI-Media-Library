package app.aaru.api

import java.util.concurrent.TimeUnit
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

/**
 * Some answers take longer than OkHttp waits by itself. Imports are worked on in the background, but
 * not all of it: approving a large plan, matching what is left and reading a Stremio library are not.
 * Nor is gathering an account's export, or deleting it. The server gives up on a request after 30
 * seconds, so by then its answer has come.
 */
internal object SlowRoutes : Interceptor {
    private const val WAIT_MILLIS = 45_000

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        return if (request.isSlow) {
            chain
                .withReadTimeout(WAIT_MILLIS, TimeUnit.MILLISECONDS)
                .withWriteTimeout(WAIT_MILLIS, TimeUnit.MILLISECONDS)
                .proceed(request)
        } else {
            chain.proceed(request)
        }
    }

    private val Request.isSlow: Boolean
        get() {
            val path = url.encodedPath
            return path.contains("/v1/imports") ||
                path.endsWith("/v1/me/export") ||
                (method == "DELETE" && path.endsWith("/v1/me"))
        }
}
