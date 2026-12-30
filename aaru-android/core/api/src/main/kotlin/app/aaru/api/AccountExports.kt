package app.aaru.api

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * The export as the server wrote it. The generated client reads its JSON into types, which loses what
 * this version of the app does not know, and cannot read its CSV.
 */
public interface AccountExports {
    /** [format] is `json` or `csv`. */
    @GET("v1/me/export")
    public suspend fun export(@Query("format") format: String): Response<ResponseBody>
}
