package app.aaru.data.account

import android.content.Context
import android.net.Uri
import android.util.JsonReader
import android.util.JsonToken
import app.aaru.api.AccountExports
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.di.IoDispatcher
import app.aaru.data.session.attempt
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

public enum class ExportFormat(internal val asked: String, internal val type: String, internal val fileName: String) {
    /** The whole account, as JSON. */
    Everything("json", "application/json", "aaru-export.json"),

    /** The library, as a CSV a spreadsheet opens and Aaru imports back. */
    Library("csv", "text/csv", "aaru-library.csv")
}

/** An export, whole, on its way to where the user wants it. */
public class ExportFile(public val name: String, public val type: String, public val bytes: ByteArray)

/** The user's own copy of what Aaru holds. */
public interface Exports {
    public suspend fun make(format: ExportFormat): CallResult<ExportFile>

    /** Writes [file] to what the system's file picker gave, and says whether it is there. */
    public suspend fun save(file: ExportFile, to: Uri): Boolean
}

internal class ExportRepository @Inject constructor(
    private val api: AccountExports,
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher
) : Exports {
    override suspend fun make(format: ExportFormat): CallResult<ExportFile> = withContext(io) {
        call({ api.export(format.asked) }) { answer ->
            answer
                .body()
                ?.bytes()
                ?.takeIf { format != ExportFormat.Everything || it.isWholeJson() }
                ?.let {
                    ExportFile(nameIn(answer.headers()["Content-Disposition"]) ?: format.fileName, format.type, it)
                }
        }
    }

    /** The place may be another app's, or in the cloud: writing can fail in any way. */
    override suspend fun save(file: ExportFile, to: Uri): Boolean = withContext(io) {
        attempt {
            // Truncating: the user may have chosen a longer file to replace.
            context.contentResolver.openOutputStream(to, "wt")?.use { it.write(file.bytes) }
        } != null
    }
}

/**
 * The server writes a long listening history while it reads it, so an export that failed half way has
 * said 200 and simply ends. Read through without keeping any of it, since it can be large.
 */
private fun ByteArray.isWholeJson(): Boolean = try {
    JsonReader(inputStream().reader()).use {
        it.skipValue()
        it.peek() == JsonToken.END_DOCUMENT
    }
} catch (_: IOException) {
    false
}

/** `attachment; filename="aaru-export-2026-12-30.json"` gives `aaru-export-2026-12-30.json`. */
private fun nameIn(disposition: String?): String? = disposition
    ?.substringAfter("filename=", missingDelimiterValue = "")
    ?.substringBefore(';')
    ?.trim('"', ' ')
    ?.takeIf { it.isNotEmpty() }
