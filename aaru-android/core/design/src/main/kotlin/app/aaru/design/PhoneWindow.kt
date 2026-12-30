package app.aaru.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp

/** Whether the window is a phone's, held either way: what the iPhone app does and the iPad app does not. */
@Composable
public fun isPhoneWindow(): Boolean {
    val window = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) { minOf(window.width, window.height).toDp() } < SMALLEST_TABLET
}

private val SMALLEST_TABLET = 600.dp
