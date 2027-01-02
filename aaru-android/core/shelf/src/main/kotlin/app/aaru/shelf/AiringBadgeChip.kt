package app.aaru.shelf

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.aaru.design.AaruTheme
import app.aaru.design.Tag
import app.aaru.rules.AiringBadge

/** The accent for a start, ink for an end, as on the other clients. */
public val AiringBadge.color: Color
    @Composable
    get() = if (this == AiringBadge.Finale) AaruTheme.colors.ink else AaruTheme.colors.accent

@Composable
public fun AiringBadgeChip(badge: AiringBadge, modifier: Modifier = Modifier): Unit =
    Tag(badgeWords(badge), modifier, fill = badge.color, style = MaterialTheme.typography.labelSmall, lines = 1)
