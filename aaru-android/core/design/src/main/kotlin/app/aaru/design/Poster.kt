package app.aaru.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.aaru.rules.MediaKind
import coil3.compose.AsyncImage

/**
 * A title's art from the catalog's address, over a quiet placeholder that stays when there is none.
 * Decorative: what it sits in names the title.
 */
@Composable
public fun Poster(
    url: String?,
    kind: MediaKind,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium
) {
    Box(
        modifier
            .aspectRatio(kind.posterAspect)
            .clip(shape)
            .background(AaruTheme.colors.surface)
            // Still seen on a card, which is the same surface.
            .background(AaruTheme.colors.accent.copy(alpha = AaruAlpha.tint)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(kind.icon),
            contentDescription = null,
            tint = AaruTheme.colors.muted.copy(alpha = AaruAlpha.half)
        )
        AsyncImage(url, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

/** Wide art across the top of a card. */
@Composable
public fun Backdrop(url: String?, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(WIDE)
            .background(AaruTheme.colors.accent.copy(alpha = AaruAlpha.wash))
    ) {
        AsyncImage(url, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

private const val WIDE = 16f / 9f

/** A service's small mark, beside its name. */
@Composable
public fun Logo(url: String, modifier: Modifier = Modifier) {
    AsyncImage(
        url,
        contentDescription = null,
        modifier
            .size(24.dp)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(AaruTheme.colors.line),
        contentScale = ContentScale.Crop
    )
}

/** Somebody's picture, over the first letter of their [name] for while there is none. The name stands beside it. */
@Composable
public fun Face(name: String, url: String?, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(CircleShape)
            .background(AaruTheme.colors.surface)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center
    ) {
        Text(name.take(1), color = AaruTheme.colors.ink, fontWeight = FontWeight.SemiBold)
        url?.let { AsyncImage(it, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** A code another device's camera reads. Its white is the picture's own, also in the dark, or no camera would. */
@Composable
public fun QrCode(url: String, modifier: Modifier = Modifier) {
    AsyncImage(
        url,
        contentDescription = null,
        modifier
            .size(168.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(Color.White) // brand-guard: allow
            .padding(AaruSpace.small)
    )
}
