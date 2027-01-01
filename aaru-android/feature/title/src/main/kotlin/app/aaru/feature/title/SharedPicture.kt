package app.aaru.feature.title

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.data.di.IoDispatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A picture made on this device, kept where the app it is shared with can read it. There is one at a time, in the
 * cache, and it goes nowhere by itself.
 */
internal class SharedPicture @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher
) {
    /** Its address, or null when it could not be written. */
    suspend fun save(picture: ImageBitmap): Uri? = withContext(io) {
        try {
            val file = File(context.cacheDir, "shared/aaru.png")
            file.parentFile?.mkdirs()
            file.outputStream().use { picture.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, BEST, it) }
            FileProvider.getUriForFile(context, "${context.packageName}.shared", file)
        } catch (_: IOException) {
            null
        }
    }

    private companion object {
        const val BEST = 100
    }
}

/** Gets a picture ready to be shared, which outlives a turn of the phone. */
@HiltViewModel
internal class SharedPictureViewModel @Inject constructor(private val pictures: SharedPicture) : ViewModel() {
    private val saved = Channel<Uri?>(Channel.BUFFERED)

    /** Each picture's address, or null when it could not be kept. */
    val ready: Flow<Uri?> = saved.receiveAsFlow()

    fun share(picture: ImageBitmap) {
        viewModelScope.launch { saved.send(pictures.save(picture)) }
    }
}

/** The system's own sheet for the picture at [uri], which whoever is chosen may read. */
internal fun shareSheet(uri: Uri, title: String): Intent = Intent.createChooser(
    Intent(Intent.ACTION_SEND)
        .setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_TITLE, title)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // The sheet shows the picture itself only when it is clip data too.
        .apply { clipData = ClipData.newRawUri(title, uri) },
    null
)
