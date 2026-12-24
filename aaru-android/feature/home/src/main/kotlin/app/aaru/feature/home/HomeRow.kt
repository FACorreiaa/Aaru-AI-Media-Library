package app.aaru.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.SectionTitle
import app.aaru.design.StaysAtStart

/** A heading and a strip of cards. [all] is how many there are where [onAll] leads, when not all of them are here. */
@Composable
internal fun <T> HomeRow(
    title: String,
    items: List<T>,
    key: (T) -> String,
    modifier: Modifier = Modifier,
    note: String? = null,
    all: Int? = null,
    onAll: () -> Unit = {},
    card: @Composable (T) -> Unit
) {
    val strip = rememberLazyListState()
    StaysAtStart(strip, items.firstOrNull()?.let(key))
    Column(modifier, verticalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
        FlowRow(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = AaruSpace.large),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            SectionTitle(title)
            all?.let { TextButton(onAll) { Text(stringResource(R.string.home_all, it)) } }
        }
        note?.let { Muted(it, Modifier.padding(horizontal = AaruSpace.large)) }
        LazyRow(
            state = strip,
            contentPadding = PaddingValues(horizontal = AaruSpace.large),
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)
        ) {
            items(items, key = key) { card(it) }
        }
    }
}

/** A few words over a card's art. [strong] for what is about to happen. */
@Composable
internal fun ArtChip(text: String, modifier: Modifier = Modifier, strong: Boolean = false) {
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

@Composable
internal fun CardName(text: String, modifier: Modifier = Modifier, lines: Int = 2) {
    Text(
        text,
        modifier,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis
    )
}
