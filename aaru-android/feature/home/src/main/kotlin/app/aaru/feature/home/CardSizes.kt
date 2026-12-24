package app.aaru.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How wide Home's cards are in this window, at this text size. */
internal class CardSizes(val wide: Dp, val poster: Dp, val banner: Dp, val isWide: Boolean) {
    companion object {
        private val WIDE = 760.dp
        private const val LARGE_TEXT = 1.5f

        /** With large text a card takes the window's width, less a little so the next one shows. */
        @Composable
        fun of(window: Dp): CardSizes {
            val isWide = window >= WIDE
            val scale = LocalDensity.current.fontScale
            val most = window - 48.dp
            val fits = { compact: Dp, wide: Dp ->
                if (scale > LARGE_TEXT) minOf(most, compact * scale) else minOf(most, if (isWide) wide else compact)
            }
            val poster = if (isWide) 150.dp else 128.dp
            return CardSizes(
                wide = fits(300.dp, 340.dp),
                poster = poster * scale.coerceIn(1f, LARGE_TEXT),
                banner = fits(240.dp, 260.dp),
                isWide = isWide
            )
        }
    }
}
