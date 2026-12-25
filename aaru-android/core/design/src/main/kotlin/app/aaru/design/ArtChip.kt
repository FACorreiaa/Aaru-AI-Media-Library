package app.aaru.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** A few words over a card's art. [strong] for what is about to happen. */
@Composable
public fun ArtChip(text: String, modifier: Modifier = Modifier, strong: Boolean = false) {
    val colors = AaruTheme.colors
    Text(
        text,
        modifier
            .padding(AaruSpace.small)
            .clip(MaterialTheme.shapes.medium)
            .background(if (strong) colors.accent else colors.scrim)
            .padding(horizontal = AaruSpace.small, vertical = 2.dp),
        color = if (strong) colors.onAccent else colors.onScrim,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}
