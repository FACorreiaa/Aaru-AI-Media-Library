package app.aaru.feature.discover

import android.icu.text.ListFormatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.DiscoverRow
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.rules.key
import app.aaru.shelf.CardRow
import app.aaru.shelf.CardSizes
import app.aaru.shelf.CatalogPoster
import app.aaru.shelf.CatalogTaps

@Composable
internal fun sectionWords(section: DiscoverSection): String = stringResource(
    when (section) {
        DiscoverSection.Today -> R.string.discover_today
        DiscoverSection.OnAir -> R.string.discover_on_air
        DiscoverSection.Seasons -> R.string.discover_seasons
    }
)

/** "TMDB and AniList", as the reader's language joins them. */
@Composable
@ReadOnlyComposable
internal fun listWords(names: List<String>): String =
    ListFormatter.getInstance(LocalLocale.current.platformLocale).format(names)

/** Whose data it is. */
@Composable
internal fun Credit(providers: List<String>, modifier: Modifier = Modifier) {
    if (providers.isNotEmpty()) {
        Muted(stringResource(R.string.discover_credit, listWords(providers)), modifier, small = true)
    }
}

/** What is shown is from before, and [why]. */
@Composable
internal fun Behind(why: CallResult.Failure, modifier: Modifier = Modifier) {
    val offline = why == CallResult.Offline
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painterResource(if (offline) Design.drawable.ic_offline else Design.drawable.ic_problem),
            contentDescription = null,
            Modifier.size(18.dp),
            tint = AaruTheme.colors.muted
        )
        Muted(stringResource(if (offline) R.string.discover_offline else R.string.discover_not_updated))
    }
}

/** Pulling down reads it again. Only a pull shows the spinner, not a load that began by itself. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Refreshes(loading: Boolean, onRefresh: () -> Unit, content: @Composable () -> Unit) {
    var pulled by remember { mutableStateOf(false) }
    if (!loading) pulled = false
    PullToRefreshBox(
        isRefreshing = pulled && loading,
        onRefresh = {
            pulled = true
            onRefresh()
        },
        modifier = Modifier.fillMaxSize()
    ) { content() }
}

@Composable
internal fun Loading() = Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }

/** A message in the middle, which can still be pulled. */
@Composable
internal fun Filling(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.Center,
    content = content
)

/** How wide a grid's posters are at least: wider in a wide window, and with large text. */
@Composable
internal fun posterWidth(window: Dp): Dp {
    val width = if (window >= WIDE) 140.dp else 104.dp
    return width * LocalDensity.current.fontScale.coerceIn(1f, LARGEST)
}

private val WIDE = 760.dp
private const val LARGEST = 1.5f

/** One of the server's rows. [more] says what is where [onMore] leads. */
@Composable
internal fun CatalogRow(
    row: DiscoverRow,
    known: Known,
    sizes: CardSizes,
    taps: CatalogTaps,
    more: String? = null,
    onMore: () -> Unit = {}
) {
    val cards = remember(row, known) { row.items.distinctBy { it.key }.mapNotNull { known.card(it, row.id) } }
    CardRow(row.title, cards, { it.hit.key }, note = row.note, more = more, onMore = onMore) {
        CatalogPoster(it, taps, Modifier.width(sizes.poster))
    }
}
