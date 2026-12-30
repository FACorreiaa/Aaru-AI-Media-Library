package app.aaru.shelf

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import app.aaru.design.AaruSpace
import app.aaru.design.Muted
import app.aaru.design.SectionTitle
import app.aaru.design.StaysAtStart

/** A heading and a strip of cards. [more] says what is where [onMore] leads. */
@Composable
public fun <T> CardRow(
    title: String,
    items: List<T>,
    key: (T) -> String,
    modifier: Modifier = Modifier,
    note: String? = null,
    more: String? = null,
    onMore: () -> Unit = {},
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
            more?.let { TextButton(onMore) { Text(it) } }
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

/** A card's title. */
@Composable
public fun CardName(text: String, modifier: Modifier = Modifier, lines: Int = 2) {
    Text(
        text,
        modifier,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis
    )
}

/** Opens the title a card shows. */
@Composable
public fun Modifier.opens(onOpen: () -> Unit): Modifier =
    clickable(onClickLabel = stringResource(R.string.library_open_title), onClick = onOpen)
