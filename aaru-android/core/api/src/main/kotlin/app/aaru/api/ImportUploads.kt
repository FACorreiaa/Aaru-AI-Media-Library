package app.aaru.api

import app.aaru.api.generated.models.ImportJob
import okhttp3.RequestBody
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

    /**
     * One JPEG as it is, or several as a form. Text and links go through the generated client. [kind] is a value
     * of `KindCreateCaptureImport`.
     */
    @POST("v1/imports/capture")
    public suspend fun pictures(@Body pictures: RequestBody, @Query("kind") kind: String? = null): Response<ImportJob>
}
