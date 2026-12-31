package app.aaru.widgets

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.aaru.design.AaruAlpha
import app.aaru.design.AaruColors
import app.aaru.design.AaruDarkColors
import app.aaru.design.AaruLightColors
import app.aaru.design.AaruSpace
import app.aaru.rules.AppLink

/**
 * Aaru's colours, light and dark both: the launcher takes the one the system has. Before Android 12 it cannot,
 * and a widget keeps the ones it was drawn with, so nothing on it may take its colour from a resource: that
 * would change with the system, under words that do not.
 */
internal object Tint {
    val ink = both { ink }
    val muted = both { muted }
    val accent = both { accent }
    val onAccent = both { onAccent }
    val gold = both { gold }
    val paper = both { paper }
    val surface = both { surface }
    val line = both { line.compositeOver(paper) }

    /** A day of the week, and today. */
    val day = both { surface.copy(alpha = AaruAlpha.half).compositeOver(paper) }
    val today = both { accent.copy(alpha = AaruAlpha.tint).compositeOver(paper) }

    /** A day without a tick. */
    val idle = both { muted.copy(alpha = AaruAlpha.ghost).compositeOver(paper) }

    private fun both(colour: AaruColors.() -> Color) = ColorProvider(AaruLightColors.colour(), AaruDarkColors.colour())
}

/** Behind something, in a [colour] that is not see-through: a tint covers the white it is put on. */
internal fun GlanceModifier.painted(@DrawableRes shape: Int, colour: ColorProvider): GlanceModifier =
    background(ImageProvider(shape), ContentScale.FillBounds, ColorFilter.tint(colour))

/** The sizes of a widget's words. */
internal object Type {
    val heading = 17.sp
    val title = 14.sp
    val body = 12.sp
    val small = 11.sp

    /** Only where seven days stand side by side. */
    val tiny = 10.sp
}

@Composable
internal fun Words(
    text: String,
    size: TextUnit = Type.body,
    color: ColorProvider = Tint.ink,
    strong: Boolean = false,
    lines: Int = 1,
    modifier: GlanceModifier = GlanceModifier
) = Text(
    text,
    modifier,
    TextStyle(color, size, if (strong) FontWeight.Medium else FontWeight.Normal),
    maxLines = lines
)

/** The brand paper behind every widget. What leads nowhere else opens the app. */
@Composable
internal fun Paper(content: @Composable () -> Unit) = Box(
    GlanceModifier
        .fillMaxSize()
        .appWidgetBackground()
        .painted(R.drawable.widget_paper, Tint.paper)
        .clickable(openAaru(LocalContext.current))
        .padding(AaruSpace.medium),
    content = content
)

/** Nobody is signed in, or the app was never opened. */
@Composable
internal fun SetUp() = Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
    val context = LocalContext.current
    Words(context.getString(R.string.widget_set_up), Type.title, strong = true, lines = 2)
    if (LocalSize.current.width >= WIDE) {
        Words(context.getString(R.string.widget_set_up_more), color = Tint.muted, lines = 2)
    }
}

/** From here a widget has room for more than one thing side by side. */
internal val WIDE = 200.dp

/** Room the text takes: launchers draw it at the size the user chose. */
internal val Context.textScale: Float get() = resources.configuration.fontScale

/** Cut to [size], or a flat place for it where there is none. */
@Composable
internal fun Art(bitmap: Bitmap?, size: DpSize, corner: Dp) {
    val density = LocalContext.current.resources.displayMetrics.density
    val place = GlanceModifier.size(size.width, size.height)
    if (bitmap == null) {
        Box(place.painted(R.drawable.widget_round_6, Tint.line).padding(1.dp)) {
            Box(GlanceModifier.fillMaxSize().painted(R.drawable.widget_round_6, Tint.surface)) {}
        }
    } else {
        val image = remember(bitmap, size, corner) {
            ImageProvider(bitmap.cut(size.width.pixels(density), size.height.pixels(density), corner.value * density))
        }
        Image(image, contentDescription = null, modifier = place)
    }
}

/** Named by its class: the scheme is shared with the beta, and another app could claim it. */
internal fun open(context: Context, link: AppLink): Action {
    val app = context.packageManager.getLaunchIntentForPackage(context.packageName)
    return actionStartActivity(
        Intent(Intent.ACTION_VIEW, link.uri.toUri())
            .setComponent(app?.component)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
    )
}

private fun openAaru(context: Context): Action =
    actionStartActivity(checkNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName)))
