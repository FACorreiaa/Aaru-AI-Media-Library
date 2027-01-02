package app.aaru.data.imports

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.aaru.data.di.IoDispatcher
import app.aaru.data.session.attempt
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** A file the user chose, whole. What is in it is the server's to say. */
public class ImportFile(public val name: String?, public val bytes: ByteArray)

public sealed interface PickedFile {
    public data class Read(val file: ImportFile) : PickedFile

    public data object Unreadable : PickedFile

    /** Larger than what was asked for at most. */
    public data object TooLarge : PickedFile
}

/** Reads what the system's file picker gave. */
public interface ImportFiles {
    /** At most [mostBytes] of it, so a film picked by mistake does not fill the memory. */
    public suspend fun read(picked: Uri, mostBytes: Int): PickedFile
}

internal class ContentFiles @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher
) : ImportFiles {
    /** The file may be another app's, or in the cloud: any of it can fail in any way. */
    override suspend fun read(picked: Uri, mostBytes: Int): PickedFile = withContext(io) {
        val name = attempt { context.displayName(picked) }
        val bytes = attempt { context.contentResolver.openInputStream(picked)?.use { it.upTo(mostBytes + 1) } }
        when {
            bytes == null -> PickedFile.Unreadable
            bytes.size > mostBytes -> PickedFile.TooLarge
            else -> PickedFile.Read(ImportFile(name, bytes))
        }
    }
}

/** What the app that has it calls it. It may fail in any way. */
internal fun Context.displayName(picked: Uri): String? =
    contentResolver.query(picked, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }

/** `readNBytes` is not on every Android this runs on. */
private fun InputStream.upTo(most: Int): ByteArray {
    val read = ByteArrayOutputStream()
    val part = ByteArray(DEFAULT_BUFFER_SIZE)
    while (read.size() < most) {
        val count = read(part, 0, minOf(part.size, most - read.size()))
        if (count < 0) break
        read.write(part, 0, count)
    }
    return read.toByteArray()
}
