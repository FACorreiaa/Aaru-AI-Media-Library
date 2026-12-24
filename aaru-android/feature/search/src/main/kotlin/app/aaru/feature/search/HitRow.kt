package app.aaru.feature.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Poster
import app.aaru.design.R as Design
import app.aaru.design.label
import app.aaru.design.noun
import app.aaru.rules.MediaKind
import app.aaru.rules.addableStatuses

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
            val adding = stringResource(R.string.search_adding)
            when {
                hit.item != null -> Icon(
                    painterResource(Design.drawable.ic_check),
                    stringResource(R.string.search_in_library),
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

/** A tap adds it as planned; holding offers the other statuses, and TalkBack names both. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AddButton(hit: Hit, onAdd: (LibraryStatus) -> Unit) {
    var chooses by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val planned = stringResource(LibraryStatus.wishlist.label(hit.kind))
    val says = stringResource(R.string.search_add_title, hit.title.title, planned)
    Box(
        Modifier
            .clip(CircleShape)
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = stringResource(R.string.search_add_other),
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    chooses = true
                },
                onClick = { onAdd(LibraryStatus.wishlist) }
            )
            .semantics { contentDescription = says }
            .defaultMinSize(48.dp, 48.dp),
        contentAlignment = Alignment.Center
    ) {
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
        DropdownMenu(chooses, { chooses = false }) {
            addableStatuses.forEach { status ->
                DropdownMenuItem(
                    text = { Text(stringResource(status.label(hit.kind))) },
                    onClick = {
                        chooses = false
                        onAdd(status)
                    }
                )
            }
        }
    }
}
