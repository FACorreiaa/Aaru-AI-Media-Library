package app.aaru.data.imports

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Size
import app.aaru.data.di.IoDispatcher
import app.aaru.data.session.attempt
import app.aaru.rules.MOST_PICTURES
import app.aaru.rules.PictureSlice
import app.aaru.rules.pictureSlices
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** The system's own decoder, which turns a photo upright. What else the original says of itself is not sent. */
internal class DecodedPictures @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher
) : CapturePictures {
    /** The picture may be another app's, or in the cloud: any of it can fail in any way. */
    override suspend fun read(picked: Uri): PickedPicture = withContext(io) {
        var isTooLong = false
        val jpegs = attempt {
            val picture = decoded(picked) { size ->
                isTooLong = pictureSlices(size.width, size.height).size > MOST_PICTURES
                check(!isTooLong)
            }
            pictureSlices(picture.width, picture.height).map { picture.piece(it).jpeg() }
        }
        when {
            isTooLong -> PickedPicture.TooLong
            jpegs == null -> PickedPicture.Unreadable
            else -> PickedPicture.Read(jpegs)
        }
    }

    /** At the size it is sent in, so a large original is never held whole. */
    private fun decoded(picked: Uri, checked: (Size) -> Unit): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, picked)) { decoder, info, _ ->
            checked(info.size)
            val size = info.size.sent()
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSize(size.width, size.height)
        }
}

/** The model looks at no more of a picture than this many pixels on its long edge. */
private const val LONG_EDGE = 1_568
private const val QUALITY = 85

/** Shrunk until each piece fits the long edge. */
private fun Size.sent(): Size {
    val long = maxOf(width, pictureSlices(width, height).first().height)
    if (long <= LONG_EDGE) return this
    return Size(width.shrunk(long), height.shrunk(long))
}

private fun Int.shrunk(long: Int) = (toLong() * LONG_EDGE / long).toInt().coerceAtLeast(1)

private fun Bitmap.piece(slice: PictureSlice): Bitmap = Bitmap.createBitmap(this, 0, slice.top, width, slice.height)

private fun Bitmap.jpeg(): ByteArray =
    ByteArrayOutputStream().also { compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }.toByteArray()
