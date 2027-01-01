package app.aaru.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * One short fact of a title, as a pill: its status, "Optional". [strong] for "Start here", [fill] for a
 * colour that means something.
 */
@Composable
public fun Tag(
    text: String,
    modifier: Modifier = Modifier,
    strong: Boolean = false,
    fill: Color? = null,
    style: TextStyle = MaterialTheme.typography.labelMedium,
    lines: Int = Int.MAX_VALUE
) {
    val colors = AaruTheme.colors
    val solid = fill ?: colors.ink.takeIf { strong }
    Text(
        text,
        modifier
            .clip(CircleShape)
            .background(solid ?: colors.ink.copy(alpha = AaruAlpha.tint))
            .padding(horizontal = AaruSpace.small, vertical = 2.dp),
        color = if (solid != null) colors.paper else colors.ink,
        style = style,
        fontWeight = FontWeight.SemiBold,
        overflow = TextOverflow.Ellipsis,
        maxLines = lines
    )
}
