package app.aaru.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.core.graphics.createBitmap
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/** A picture, at the largest it is drawn. */
internal data class Picture(val url: String, val largest: DpSize)

/** The pictures that came. */
internal class Artwork(private val bitmaps: Map<Picture, Bitmap>) {
    operator fun get(picture: Picture?): Bitmap? = bitmaps[picture]

    companion object {
        val None = Artwork(emptyMap())
    }
}

/**
 * A widget is drawn by the launcher, which is handed every picture whole: none is larger than it is shown.
 * They are kept in the same place as the app's.
 */
internal class Pictures(private val context: Context) {
    private val density = context.resources.displayMetrics.density

    /** Waits a moment for the network, and no longer: the words matter more. */
    suspend fun load(pictures: List<Picture>): Artwork = coroutineScope {
        val bitmaps = pictures.distinct().map { picture ->
            async { withTimeoutOrNull(PATIENCE) { bitmap(picture) }?.let { picture to it } }
        }
        Artwork(bitmaps.awaitAll().filterNotNull().toMap())
    }

    private suspend fun bitmap(picture: Picture): Bitmap? {
        val request = ImageRequest
            .Builder(context)
            .data(picture.url)
            .size(picture.largest.width.pixels(density), picture.largest.height.pixels(density))
            .scale(Scale.FILL)
            .precision(Precision.EXACT)
            .allowHardware(false)
            .build()
        return SingletonImageLoader.get(context).execute(request).image?.toBitmap()
    }

    private companion object {
        val PATIENCE = 6.seconds
    }
}

internal fun Dp.pixels(density: Float): Int = (value * density).roundToInt()

/** The middle of it, filling [width] by [height] pixels, with round corners: a launcher draws none itself. */
internal fun Bitmap.cut(width: Int, height: Int, corner: Float): Bitmap {
    val scale = maxOf(width / this.width.toFloat(), height / this.height.toFloat())
    val shader = BitmapShader(this, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    shader.setLocalMatrix(
        Matrix().apply {
            setScale(scale, scale)
            postTranslate((width - this@cut.width * scale) / 2, (height - this@cut.height * scale) / 2)
        }
    )
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).also { it.shader = shader }
    return createBitmap(width, height).also {
        Canvas(it).drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), corner, corner, paint)
    }
}
