package app.aaru.data.assistant

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.OpenableColumns
import app.aaru.data.imports.CapturePictures
import app.aaru.data.imports.ImportFile
import app.aaru.data.imports.ImportFiles
import app.aaru.data.imports.PickedFile
import app.aaru.data.imports.PickedPicture
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DeviceChatPicksTest {
    private var picture: PickedPicture = PickedPicture.Read(listOf(byteArrayOf(1)))
    private var file: PickedFile = PickedFile.Read(ImportFile(null, byteArrayOf(2)))
    private val pictures = object : CapturePictures {
        override suspend fun read(picked: Uri) = picture
    }
    private val files = object : ImportFiles {
        override suspend fun read(picked: Uri, mostBytes: Int): PickedFile {
            assertEquals(24 * 1024 * 1024, mostBytes)
            return file
        }
    }
    private val picks = DeviceChatPicks(RuntimeEnvironment.getApplication(), pictures, files)

    @Before
    fun provide() {
        Robolectric.buildContentProvider(Shelf::class.java).create(ProviderInfo().apply { authority = "shelf" })
    }

    private fun read(at: String, isPhoto: Boolean = false) = runBlocking {
        picks.read(Uri.parse("content://$at"), isPhoto)
    }

    private fun names(at: String, isPhoto: Boolean = false) = (read(at, isPhoto) as ChatPick.Ready).parts.map {
        it.name
    }

    @Test
    fun `a picture is sent as the JPEG it became, under its own name`() {
        assertEquals(listOf("list.of books.jpg"), names("shelf/list.of books.png"))
        assertEquals(listOf("Picture.jpg"), names("shelf/1000012.png", isPhoto = true))
        picture = PickedPicture.Read(List(2) { byteArrayOf(1) })
        assertEquals(listOf("list (1 of 2).jpg", "list (2 of 2).jpg"), names("shelf/list.png"))
    }

    @Test
    fun `any other file keeps its name, and one without is never called pasted`() {
        assertEquals(listOf("ratings.csv"), names("shelf/ratings.csv"))
        assertEquals(listOf("File"), names("nobody/7"))
    }

    @Test
    fun `what cannot be read says so`() {
        picture = PickedPicture.TooLong
        assertEquals(ChatPick.Problem(ChatFileProblem.PictureTooLong), read("shelf/a.png"))
        picture = PickedPicture.Unreadable
        assertEquals(ChatPick.Problem(ChatFileProblem.PictureUnreadable), read("shelf/a.png"))
        file = PickedFile.TooLarge
        assertEquals(ChatPick.Problem(ChatFileProblem.NotRead("film.mkv")), read("shelf/film.mkv"))
        file = PickedFile.Unreadable
        assertEquals(ChatPick.Problem(ChatFileProblem.NotRead(null)), read("nobody/7"))
    }
}

/** Another app's files, each named as its address ends. */
internal class Shelf : ContentProvider() {
    override fun onCreate() = true

    override fun getType(uri: Uri) = if (uri.toString().endsWith("png")) "image/png" else "text/csv"

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?
    ): Cursor = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf(uri.lastPathSegment)) }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
}
