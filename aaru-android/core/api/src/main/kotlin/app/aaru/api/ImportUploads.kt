package app.aaru.api

import app.aaru.api.generated.models.ImportJob
import java.util.concurrent.TimeUnit
import okhttp3.Interceptor
import okhttp3.RequestBody
import okhttp3.Response as HttpResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Query

/** The import routes whose body is the file itself. The generated client would send its path as JSON. */
public interface ImportUploads {
    /** [source] is a value of `SourceCreateCSVImport`. The body's own type tells listening history from an export. */
    @POST("v1/imports/csv")
    public suspend fun export(
        @Query("source") source: String,
        @Query("filename") filename: String?,
        @Body file: RequestBody
    ): Response<ImportJob>

    /** A pasted list of shows or a calendar file: the server tells which. */
    @POST("v1/imports/cat")
    public suspend fun cat(@Body shows: RequestBody): Response<ImportJob>
}

/**
 * Imports are worked on in the background, but not all of it: approving a large plan, matching what
 * is left and reading a Stremio library take longer than OkHttp waits by itself. The server gives up
 * on a request after 30 seconds, so by then its answer has come.
 */
internal object PatientImports : Interceptor {
    private const val WAIT_MILLIS = 45_000

    override fun intercept(chain: Interceptor.Chain): HttpResponse {
        val request = chain.request()
        val isImport = request.url.encodedPath.contains("/v1/imports")
        return if (isImport) {
            chain
                .withReadTimeout(WAIT_MILLIS, TimeUnit.MILLISECONDS)
                .withWriteTimeout(WAIT_MILLIS, TimeUnit.MILLISECONDS)
                .proceed(request)
        } else {
            chain.proceed(request)
        }
    }
}
