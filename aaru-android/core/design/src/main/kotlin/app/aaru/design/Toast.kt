package app.aaru.design

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Something was written, nothing had to be ("Already caught up"), or it failed. */
public enum class ToastTone { Done, Quiet, Problem }

/** One line at the bottom after a write. A [ToastTone.Problem] stays until it is dismissed. */
public data class Toast(
    override val message: String,
    val tone: ToastTone = ToastTone.Done,
    /** The word that takes the write back, when it can be. */
    override val actionLabel: String? = null
) : SnackbarVisuals {
    override val withDismissAction: Boolean get() = tone == ToastTone.Problem
    override val duration: SnackbarDuration
        get() = when {
            tone == ToastTone.Problem -> SnackbarDuration.Indefinite
            actionLabel != null -> SnackbarDuration.Long
            else -> SnackbarDuration.Short
        }
}

/** Shows [toast] in place of any before it, and says whether the user took the write back. */
public suspend fun SnackbarHostState.show(toast: Toast): Boolean {
    currentSnackbarData?.dismiss()
    return showSnackbar(toast) == SnackbarResult.ActionPerformed
}

@Composable
public fun ToastHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) { data ->
        (data.visuals as? Toast)?.let { ToastCard(it, data::performAction, data::dismiss) }
    }
}

@Composable
internal fun ToastCard(toast: Toast, onUndo: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AaruTheme.colors
    val icon = when (toast.tone) {
        ToastTone.Done -> R.drawable.ic_check_circle
        ToastTone.Quiet -> R.drawable.ic_check
        ToastTone.Problem -> R.drawable.ic_problem
    }
    Surface(
        modifier
            .padding(horizontal = AaruSpace.large, vertical = AaruSpace.small)
            .widthIn(max = 560.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.large,
        color = if (toast.tone == ToastTone.Problem) colors.danger else colors.ink,
        contentColor = colors.paper
    ) {
        Row(Modifier.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), contentDescription = null, Modifier.padding(start = AaruSpace.large))
            Text(
                toast.message,
                Modifier
                    .weight(1f)
                    .padding(horizontal = AaruSpace.medium, vertical = AaruSpace.medium)
            )
            toast.actionLabel?.let {
                TextButton(onClick = onUndo) { Text(it, color = colors.paper, fontWeight = FontWeight.SemiBold) }
            }
            if (toast.withDismissAction) {
                IconButton(onClick = onDismiss) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.dismiss))
                }
            }
        }
    }
}
