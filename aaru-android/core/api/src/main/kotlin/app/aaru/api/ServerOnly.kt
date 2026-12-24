package app.aaru.api

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Runs [inner] on requests to Aaru's own [server] and leaves every other request alone. One client
 * loads posters too, from other companies' hosts: they must never get the session's token, and a
 * 401 from one of them says nothing about the session.
 */
internal class ServerOnly(private val server: HttpUrl, private val inner: Interceptor) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val url = chain.request().url
        val isServer = url.scheme == server.scheme && url.host == server.host && url.port == server.port
        return if (isServer) inner.intercept(chain) else chain.proceed(chain.request())
    }
}
