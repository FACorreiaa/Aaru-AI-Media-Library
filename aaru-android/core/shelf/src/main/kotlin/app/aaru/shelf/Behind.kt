package app.aaru.shelf

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.R as Design

/** What is shown is from before, and [why]. */
@Composable
public fun Behind(why: CallResult.Failure, modifier: Modifier = Modifier) {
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
        Muted(stringResource(if (offline) R.string.behind_offline else R.string.behind_not_updated))
    }
}
