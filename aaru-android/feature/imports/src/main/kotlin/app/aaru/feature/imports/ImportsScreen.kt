package app.aaru.feature.imports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.TraktConnection
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.BETWEEN
import app.aaru.design.MainButton
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.SectionTitle
import app.aaru.design.StaysAtStart
import app.aaru.rules.ImportGroup
import app.aaru.rules.ImportSource
import app.aaru.rules.isWorking
import app.aaru.rules.matched
import app.aaru.shelf.importName
import app.aaru.shelf.importStateWords
import app.aaru.shelf.sourceName

/** What the user can do on the page. The empty defaults are for previews and pictures. */
internal class ImportsCallbacks(
    val onBack: () -> Unit = {},
    val onOpen: (ImportJob) -> Unit = {},
    val onSource: (ImportSource) -> Unit = {},
    val onUsername: (String) -> Unit = {},
    val onCloseUsername: () -> Unit = {},
    val trakt: TraktCallbacks = TraktCallbacks()
)

internal class TraktCallbacks(
    val onConnect: () -> Unit = {},
    val onImport: () -> Unit = {},
    val onDisconnect: () -> Unit = {}
)

/** Every source, what is under way, and what came of the imports before (UX-026). */
@Composable
internal fun ImportsScreen(
    state: ImportsState,
    toasts: SnackbarHostState,
    on: ImportsCallbacks,
    modifier: Modifier = Modifier,
    end: @Composable () -> Unit = {}
) {
    ImportPage(stringResource(R.string.import_title), toasts, on.onBack, modifier, end) {
        val list = rememberLazyListState()
        StaysAtStart(list, listOf(state.index.problem, state.underWay.firstOrNull()?.id))
        LazyColumn(
            Modifier
                .widthIn(max = WIDEST)
                .fillMaxHeight(),
            state = list,
            contentPadding = PaddingValues(bottom = AaruSpace.xxlarge)
        ) {
            state.index.problem?.let { item("behind") { Behind(it, Modifier.inset()) } }
            if (state.underWay.isNotEmpty()) {
                title(R.string.import_under_way)
                items(state.underWay, key = { it.id.toString() }) { JobRow(it, on.onOpen, Modifier.animateItem()) }
            }
            title(R.string.import_group_trakt)
            item("trakt") { Trakt(state.trakt, state.doing, on.trakt) }
            ImportGroup.entries.forEach { group ->
                title(group.title)
                items(ImportSource.entries.filter { it.group == group }, key = { it.name }) {
                    SourceRow(it, state.doing, on.onSource)
                }
                if (group == ImportGroup.AnythingElse) item("note") { GroupNote(R.string.import_note) }
                if (group == ImportGroup.Music) item("music note") { GroupNote(R.string.import_note_music) }
            }
            title(R.string.import_done)
            if (state.done.isEmpty()) item("none") { GroupNote(state.noneWords) }
            items(state.done, key = { it.id.toString() }) { JobRow(it, on.onOpen, Modifier.animateItem()) }
        }
    }
    state.asking?.let { UsernameDialog(it, on.onUsername, on.onCloseUsername) }
}

private val ImportsState.noneWords: Int
    get() = when {
        index.jobs == null && index.problem != null -> R.string.import_failed_to_load
        index.jobs == null -> R.string.import_loading
        underWay.isEmpty() -> R.string.import_none
        else -> R.string.import_none_done
    }

private fun Modifier.inset() = padding(horizontal = AaruSpace.large, vertical = AaruSpace.small)

private fun LazyListScope.title(words: Int) = item("title $words") {
    SectionTitle(
        stringResource(words),
        Modifier.padding(start = AaruSpace.large, end = AaruSpace.large, top = AaruSpace.xlarge)
    )
}

@Composable
private fun GroupNote(words: Int) = Note(stringResource(words), Modifier.inset())

@Composable
private fun SourceRow(source: ImportSource, doing: Doing?, onSource: (ImportSource) -> Unit) {
    val starting = doing == Doing.Starting(source)
    val busy = stringResource(Design.string.working)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = doing == null) { onSource(source) }
            .semantics { if (starting) stateDescription = busy }
            .heightIn(min = 64.dp)
            .padding(horizontal = AaruSpace.large, vertical = AaruSpace.medium),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(source.title),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Note(stringResource(source.hint))
        }
        if (starting) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) else Next()
    }
}

@Composable
private fun Next() =
    Icon(painterResource(Design.drawable.ic_next), contentDescription = null, tint = AaruTheme.colors.muted)

/** An import by the name of its file, where it came from, and how far it is. */
@Composable
private fun JobRow(job: ImportJob, onOpen: (ImportJob) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clickable { onOpen(job) }
            .heightIn(min = 64.dp)
            .padding(horizontal = AaruSpace.large, vertical = AaruSpace.medium),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)) {
            Text(
                importName(job),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val failed = job.state == ImportJob.State.failed
            Text(
                stringResource(job.sourceName) + BETWEEN + importStateWords(job),
                color = if (failed) AaruTheme.colors.danger else AaruTheme.colors.muted,
                style = MaterialTheme.typography.bodyMedium
            )
            job.matched?.takeIf { job.isWorking }?.let { matched ->
                LinearProgressIndicator({ matched }, Modifier.fillMaxWidth())
            }
        }
        Next()
    }
}

@Composable
private fun Trakt(connection: TraktConnection?, doing: Doing?, on: TraktCallbacks) {
    Column(Modifier.inset(), verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
        if (connection?.connected == true) {
            val name = connection.username ?: stringResource(R.string.import_trakt_account)
            Text(stringResource(R.string.import_trakt_connected, name), style = MaterialTheme.typography.bodyLarge)
            MainButton(
                stringResource(R.string.import_trakt_import),
                on.onImport,
                enabled = doing == null,
                working = doing == TraktStep.Import
            )
            TextButton(on.onDisconnect, Modifier.fillMaxWidth(), enabled = doing == null) {
                Text(stringResource(R.string.import_trakt_disconnect), color = AaruTheme.colors.danger)
            }
        } else {
            MainButton(
                stringResource(R.string.import_trakt_connect),
                on.onConnect,
                enabled = doing == null && connection != null,
                working = doing == TraktStep.Connect
            )
        }
        Note(stringResource(R.string.import_trakt_note))
        Muted(stringResource(R.string.import_trakt_not_endorsed))
    }
}
