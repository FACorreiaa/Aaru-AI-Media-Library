package app.aaru.design

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource

/** The standing owl's width over its height, with or without its picture. */
public const val OWL_ASPECT: Float = 720f / 877f

/** The mascot, standing, with a little of its amber light behind it. Still until AND-096. */
@Composable
public fun Owl(modifier: Modifier = Modifier) {
    val gold = AaruTheme.colors.gold
    Image(
        painter = painterResource(R.drawable.owl_standing),
        contentDescription = stringResource(R.string.owl_description),
        modifier = modifier
            .aspectRatio(OWL_ASPECT)
            .drawBehind {
                val light = listOf(gold.copy(alpha = OWL_LIGHT), gold.copy(alpha = 0f))
                drawRect(Brush.radialGradient(light, radius = size.minDimension / 2))
            }
    )
}

@Composable
public fun Wordmark(modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(R.drawable.wordmark),
        contentDescription = stringResource(R.string.wordmark_description),
        modifier = modifier,
        tint = AaruTheme.colors.ink
    )
}

private const val OWL_LIGHT = 0.14f
