package app.aaru.design

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** The one thing to do on a page. While [working] it keeps its size, turns, and takes no tap. */
@Composable
public fun MainButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    working: Boolean = false
) {
    val busy = stringResource(R.string.working)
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
            Text(
                text,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                // Large text breaks a long label in two.
                textAlign = TextAlign.Center
            )
        }
    }
}
