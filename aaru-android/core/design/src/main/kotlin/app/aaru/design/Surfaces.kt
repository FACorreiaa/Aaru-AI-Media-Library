package app.aaru.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/** A card (DESIGN.md "Elevation"): Surface, the card radius and a hairline, never a shadow. */
@Composable
public fun Modifier.card(): Modifier = clip(MaterialTheme.shapes.extraLarge)
    .background(AaruTheme.colors.surface)
    .border(1.dp, AaruTheme.colors.line, MaterialTheme.shapes.extraLarge)
