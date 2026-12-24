package app.aaru.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** What a screen says in place of its content: nothing here yet, nothing found, or it did not load. */
@Composable
public fun OwlMessage(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actions: @Composable ColumnScope.() -> Unit = {}
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = AaruSpace.xxlarge, vertical = AaruSpace.section),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)
    ) {
        Owl(
            Modifier
                .height(112.dp)
                .clearAndSetSemantics { }
        )
        Text(
            title,
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Text(
            message,
            Modifier.widthIn(max = 420.dp),
            color = AaruTheme.colors.muted,
            textAlign = TextAlign.Center
        )
        actions()
    }
}

/**
 * The first load failed and there is nothing to show. A failure never reads as an empty screen; a
 * later one goes to the toast, over what is already there.
 */
@Composable
public fun LoadFailed(title: String, message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    OwlMessage(title, message, modifier) {
        Button(onClick = onRetry) { Text(stringResource(R.string.try_again)) }
    }
}
