package app.aaru.shelf

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.rules.AiringBadge

/** The accent for a start, ink for an end, as on the other clients. */
public val AiringBadge.color: Color
    @Composable
    get() = if (this == AiringBadge.Finale) AaruTheme.colors.ink else AaruTheme.colors.accent

@Composable
public fun AiringBadgeChip(badge: AiringBadge, modifier: Modifier = Modifier) {
    Text(
        badgeWords(badge),
        modifier
            .clip(CircleShape)
            .background(badge.color)
            .padding(horizontal = AaruSpace.small, vertical = 2.dp),
        color = AaruTheme.colors.paper,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        maxLines = 1
    )
}
