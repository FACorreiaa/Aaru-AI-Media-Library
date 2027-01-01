package app.aaru.feature.assistant

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.ChatSource
import app.aaru.api.link
import app.aaru.api.site
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted

/** The web pages an answer cites (ASK-004), each opening in the browser. */
@Composable
internal fun Sources(sources: List<ChatSource>, onPage: (String) -> Unit) {
    val pages = sources.mapNotNull { source -> source.link?.let { source to it } }
    if (pages.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        Muted(stringResource(R.string.assistant_sources), Modifier.semantics { heading() }, small = true)
        pages.forEach { (source, link) -> Page(source) { onPage(link.toString()) } }
    }
}

@Composable
private fun Page(source: ChatSource, onOpen: () -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .clickable(onClickLabel = stringResource(R.string.assistant_open_page), onClick = onOpen)
        .heightIn(min = 48.dp),
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
    verticalAlignment = Alignment.CenterVertically
) {
    Text(
        source.title.ifBlank { source.site },
        Modifier.weight(1f, fill = false),
        color = AaruTheme.colors.accent,
        style = MaterialTheme.typography.bodyMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
    if (source.title.isNotBlank()) Muted(source.site, small = true, lines = 1)
}
