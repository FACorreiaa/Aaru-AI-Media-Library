package app.aaru.feature.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.AddTitle
import app.aaru.design.Poster
import app.aaru.design.R as Design
import app.aaru.design.noun
import app.aaru.rules.MediaKind

@Composable
internal fun HitRow(hit: Hit, on: SearchCallbacks, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.search_open)) { on.onOpen(hit) }
            .padding(horizontal = AaruSpace.large, vertical = AaruSpace.small),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Poster(hit.title.posterUrl, hit.kind, Modifier.width(52.dp))
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
        ) {
            Text(
                hit.title.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                detail(hit),
                color = AaruTheme.colors.muted,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(Modifier.defaultMinSize(48.dp, 48.dp), contentAlignment = Alignment.Center) {
            val adding = stringResource(Design.string.adding)
            when {
                hit.item != null -> Icon(
                    painterResource(Design.drawable.ic_check),
                    stringResource(Design.string.in_library),
                    tint = AaruTheme.colors.accent
                )

                hit.adding -> CircularProgressIndicator(
                    Modifier
                        .size(24.dp)
                        .semantics { contentDescription = adding },
                    strokeWidth = 2.dp
                )

                else -> AddButton(hit) { on.onAdd(hit, it) }
            }
        }
    }
}

/** "Show · 2022", "Book · 2016 · James Clear", or an album's artist and year. */
@Composable
private fun detail(hit: Hit): String {
    val title = hit.title
    val year = title.year?.toString()
    val parts = if (hit.kind == MediaKind.Music) {
        listOf(title.byline, year)
    } else {
        listOf(stringResource(hit.kind.noun), year, title.byline)
    }
    return parts.filterNotNull().joinToString(" · ")
}

@Composable
private fun AddButton(hit: Hit, onAdd: (LibraryStatus) -> Unit) = AddTitle(hit.title.title, hit.kind, onAdd) {
    Surface(
        Modifier.clearAndSetSemantics { },
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, AaruTheme.colors.lineStrong)
    ) {
        Text(
            stringResource(R.string.search_add),
            Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.small),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}
