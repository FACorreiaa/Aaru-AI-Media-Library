package app.aaru.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

@Composable
public fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
public fun Muted(text: String, modifier: Modifier = Modifier, small: Boolean = false, lines: Int = 2) {
    Text(
        text,
        modifier,
        color = AaruTheme.colors.muted,
        style = if (small) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis
    )
}
