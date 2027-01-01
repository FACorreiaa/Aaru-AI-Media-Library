package app.aaru.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** One short fact of a title, as a pill: its status, "Optional". [strong] for "Start here". */
@Composable
public fun Tag(text: String, modifier: Modifier = Modifier, strong: Boolean = false) {
    val colors = AaruTheme.colors
    Text(
        text,
        modifier
            .clip(CircleShape)
            .background(if (strong) colors.ink else colors.ink.copy(alpha = AaruAlpha.tint))
            .padding(horizontal = AaruSpace.small, vertical = 2.dp),
        color = if (strong) colors.paper else colors.ink,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold
    )
}
