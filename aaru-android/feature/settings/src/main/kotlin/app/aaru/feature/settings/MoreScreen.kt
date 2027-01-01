package app.aaru.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.AskAaruButton
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.icon
import app.aaru.design.label
import app.aaru.rules.MediaKind
import app.aaru.rules.pagedKinds

/** The More tab: the way to what the bar has no room for. It grows as those pages are built. */
@Composable
public fun MoreRoute(places: MorePlaces, modifier: Modifier = Modifier) {
    val model = hiltViewModel<MoreViewModel>()
    val hasSports by model.hasSports.collectAsStateWithLifecycle()
    LaunchedEffect(model) { model.look() }
    MoreScreen(places, modifier, hasSports)
}

/** [hasSports]: the server has Sports. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MoreScreen(places: MorePlaces, modifier: Modifier = Modifier, hasSports: Boolean = true) {
    Scaffold(
        modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.more_title),
                        Modifier.semantics { heading() },
                        fontWeight = FontWeight.SemiBold
                    )
                },
                actions = { AskAaruButton("more") },
                windowInsets = WindowInsets.statusBars
            )
        },
        contentWindowInsets = WindowInsets()
    ) { inside ->
        Box(
            Modifier
                .padding(inside)
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).widthIn(max = WIDEST)) {
                pagedKinds.forEach { kind ->
                    Destination(kind.icon, stringResource(kind.label), stringResource(kind.body)) {
                        places.onKind(kind)
                    }
                }
                if (hasSports) {
                    Destination(
                        Design.drawable.ic_sport,
                        stringResource(R.string.more_sports),
                        stringResource(R.string.more_sports_body),
                        { places.onPage(MorePage.Sports) }
                    )
                }
                Destination(
                    Design.drawable.ic_graph,
                    stringResource(R.string.more_worlds),
                    stringResource(R.string.more_worlds_body),
                    { places.onPage(MorePage.Worlds) }
                )
                Destination(
                    R.drawable.ic_imported,
                    stringResource(R.string.more_import),
                    stringResource(R.string.more_import_body),
                    { places.onPage(MorePage.Import) }
                )
                Destination(
                    R.drawable.ic_history,
                    stringResource(Design.string.history),
                    stringResource(R.string.more_history_body),
                    { places.onPage(MorePage.History) }
                )
                Destination(
                    R.drawable.ic_export,
                    stringResource(R.string.your_data),
                    stringResource(R.string.more_data_body),
                    { places.onPage(MorePage.Data) }
                )
                Destination(
                    R.drawable.ic_account,
                    stringResource(R.string.account),
                    stringResource(R.string.more_account_body),
                    { places.onPage(MorePage.Account) }
                )
            }
        }
    }
}

@get:StringRes
private val MediaKind.body: Int
    get() = when (this) {
        MediaKind.Manga -> R.string.more_manga_body
        MediaKind.Music -> R.string.more_music_body
        else -> R.string.more_books_body
    }

@Composable
private fun Destination(icon: Int, name: String, body: String, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .heightIn(min = 64.dp)
            .padding(horizontal = AaruSpace.large, vertical = AaruSpace.small),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.large),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = AaruTheme.colors.accent)
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Muted(body)
        }
        Icon(painterResource(Design.drawable.ic_next), contentDescription = null, tint = AaruTheme.colors.muted)
    }
}

/** A list's lines stay short enough to read on a wide window. */
internal val WIDEST = 720.dp
