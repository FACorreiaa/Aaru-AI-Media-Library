package app.aaru.feature.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.LoadFailed
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.ToastHost
import app.aaru.shelf.failureWords

/** The widest a column of lines gets: past it the eye loses its line. */
internal val WIDEST = 720.dp

/** Every page here: its name, the way back, and one line at the bottom for what came of a tap. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportPage(
    title: String,
    toasts: SnackbarHostState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) = Scaffold(
    modifier.imePadding(),
    topBar = {
        TopAppBar(
            title = {
                Text(
                    title,
                    Modifier.semantics { heading() },
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            navigationIcon = {
                IconButton(onBack) {
                    Icon(painterResource(Design.drawable.ic_back), stringResource(Design.string.back))
                }
            },
            windowInsets = WindowInsets.statusBars,
            colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = AaruTheme.colors.paper)
        )
    },
    snackbarHost = { ToastHost(toasts) },
    contentWindowInsets = WindowInsets()
) { inside ->
    Box(
        Modifier
            .padding(inside)
            .fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
        content = content
    )
}

/** Nothing has come yet: it is on its way, or [why] says why not. */
@Composable
internal fun BoxScope.NotHere(why: CallResult.Failure?, onRetry: () -> Unit) {
    if (why == null) {
        CircularProgressIndicator(Modifier.align(Alignment.Center))
    } else {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center
        ) {
            LoadFailed(stringResource(R.string.import_failed_to_load), failureWords(why), onRetry)
        }
    }
}

/** The one thing to do on a page. While [working] it keeps its size, turns, and takes no tap. */
@Composable
internal fun MainButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    working: Boolean = false
) {
    val busy = stringResource(Design.string.working)
    Button(
        onClick,
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .semantics { if (working) stateDescription = busy },
        enabled = enabled && !working,
        shape = CircleShape
    ) {
        if (working) {
            CircularProgressIndicator(Modifier.size(20.dp), color = AaruTheme.colors.muted, strokeWidth = 2.dp)
        } else {
            Text(text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** What a part of the page means, whole: it is read once, and cut short it would mislead. */
@Composable
internal fun Note(text: String, modifier: Modifier = Modifier) = Muted(text, modifier, lines = Int.MAX_VALUE)

/** Why what shows may be out of date. */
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
        Muted(stringResource(if (offline) R.string.import_behind else R.string.import_not_updated))
    }
}
