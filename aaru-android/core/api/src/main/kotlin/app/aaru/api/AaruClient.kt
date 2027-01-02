package app.aaru.api

import app.aaru.api.generated.DefaultApi
import java.lang.reflect.Type
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Converter
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * Builds the `/v1` client the way `Client.aaru(...)` does for the Apple apps: the session's
 * bearer token, then the time zone.
 *
 * There is no retry interceptor. The Apple client sends a read again once when a pooled
 * connection turned out to be dead; OkHttp already does that itself
 * (`retryOnConnectionFailure`), and only for requests that never reached the server.
 */
public object AaruClient {
    /** The token and the time zone go to [server] alone. Any other host gets a plain request. */
    public fun http(
        server: HttpUrl,
        token: () -> String?,
        onUnauthorized: (rejected: String) -> Unit,
        zone: () -> ZoneId = { ZoneId.systemDefault() },
        base: OkHttpClient = OkHttpClient()
    ): OkHttpClient = base
        .newBuilder()
        .addInterceptor(ServerOnly(server, SessionInterceptor(token, onUnauthorized)))
        .addInterceptor(ServerOnly(server, TimeZoneInterceptor(zone)))
        .addInterceptor(ServerOnly(server, SlowRoutes))
        .build()

    public fun api(baseUrl: HttpUrl, http: OkHttpClient, json: Json = AaruJson): DefaultApi =
        retrofit(baseUrl, http, json).create(DefaultApi::class.java)

    /** The routes of the same server that take a file. */
    public fun uploads(baseUrl: HttpUrl, http: OkHttpClient): ImportUploads =
        retrofit(baseUrl, http, AaruJson).create(ImportUploads::class.java)

    /** The route of the same server that takes a spoken question. */
    public fun voice(baseUrl: HttpUrl, http: OkHttpClient): VoiceUploads =
        retrofit(baseUrl, http, AaruJson).create(VoiceUploads::class.java)

    /** The route of the same server that takes a chat's files. */
    public fun chatUploads(baseUrl: HttpUrl, http: OkHttpClient): ChatUploads =
        retrofit(baseUrl, http, AaruJson).create(ChatUploads::class.java)

    /** The account's export, as the server wrote it. */
    public fun exports(baseUrl: HttpUrl, http: OkHttpClient): AccountExports =
        retrofit(baseUrl, http, AaruJson).create(AccountExports::class.java)

    private fun retrofit(baseUrl: HttpUrl, http: OkHttpClient, json: Json): Retrofit = Retrofit
        .Builder()
        .baseUrl(baseUrl)
        .client(http)
        .addConverterFactory(TimesInQueries)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
}

/** The server refuses a time without seconds, which is how Kotlin writes midnight when left to itself. */
private object TimesInQueries : Converter.Factory() {
    override fun stringConverter(
        type: Type,
        annotations: Array<out Annotation>,
        retrofit: Retrofit
    ): Converter<*, String>? = if (type == OffsetDateTime::class.java) {
        Converter<OffsetDateTime, String> { DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(it) }
    } else {
        null
    }
}
