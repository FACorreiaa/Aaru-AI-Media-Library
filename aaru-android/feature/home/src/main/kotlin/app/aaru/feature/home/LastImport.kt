package app.aaru.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import app.aaru.api.generated.models.ImportJob
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.card
import app.aaru.rules.isWorking
import app.aaru.rules.matched
import app.aaru.shelf.importName
import app.aaru.shelf.importStateWords

/** The newest import and how far it is, so a plan that waits is not forgotten. */
@Composable
internal fun LastImport(job: ImportJob, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .card()
            .clickable(onClick = onOpen)
            .padding(AaruSpace.large),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)) {
            Muted(stringResource(R.string.home_last_import), small = true)
            Text(
                importName(job),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val failed = job.state == ImportJob.State.failed
            Text(
                importStateWords(job),
                color = if (failed) AaruTheme.colors.danger else AaruTheme.colors.muted,
                style = MaterialTheme.typography.bodyMedium
            )
            job.matched?.takeIf { job.isWorking }?.let { matched ->
                LinearProgressIndicator({ matched }, Modifier.fillMaxWidth())
            }
        }
        Icon(painterResource(Design.drawable.ic_next), contentDescription = null, tint = AaruTheme.colors.muted)
    }
}
