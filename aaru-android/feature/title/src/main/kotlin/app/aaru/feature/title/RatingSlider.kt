package app.aaru.feature.title

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruTheme
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * A rating from 0 to 10 in half points (LIB-009): the number large, the slider under it, and Clear.
 * [onRate] is told once, when the thumb is let go. Not rated rests in the middle with no fill, so it
 * never reads as a 0, and letting go there gives a 5.
 */
@Composable
internal fun RatingSlider(rating: BigDecimal?, onRate: (BigDecimal?) -> Unit, modifier: Modifier = Modifier) {
    val saved = rating?.toFloat()
    val slider = rememberSliderState(saved ?: RESTING, STEPS, 0f..HIGHEST)
    // Moved and not yet in [rating], which takes over again as soon as it changes.
    var moved by remember { mutableStateOf(false) }
    val rest = {
        moved = false
        slider.value = saved ?: RESTING
    }
    LaunchedEffect(saved) { rest() }
    val colors = AaruTheme.colors
    val shown = if (moved) slider.value else saved
    val words = shown?.let { ratingWords(it.toHalves(), LocalLocale.current.platformLocale) }
    val name = stringResource(R.string.rating)
    val spoken = words?.let { stringResource(R.string.rating_spoken, it) } ?: stringResource(R.string.rating_none)
    Column(modifier) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f))
            if (shown != null) {
                val clear = stringResource(R.string.rating_clear_description)
                TextButton(
                    {
                        rest()
                        onRate(null)
                    },
                    Modifier.semantics { contentDescription = clear }
                ) { Text(stringResource(R.string.rating_clear)) }
            }
        }
        // The slider says the same, and the line keeps its height so rating a title moves nothing under it.
        Row(Modifier.clearAndSetSemantics { }) {
            Text(
                words ?: "",
                Modifier.alignByBaseline(),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                stringResource(if (words == null) R.string.rating_none else R.string.rating_of),
                Modifier.alignByBaseline(),
                color = colors.muted
            )
        }
        Slider(
            state = slider,
            onValueChange = {
                slider.value = it
                moved = true
            },
            modifier = Modifier.semantics {
                contentDescription = name
                stateDescription = spoken
            },
            onValueChangeFinished = { onRate(slider.value.toHalves()) },
            colors = SliderDefaults.colors(
                thumbColor = if (shown == null) colors.muted else colors.accent,
                activeTrackColor = if (shown == null) colors.lineStrong else colors.accent,
                activeTickColor = Color.Transparent,
                inactiveTrackColor = colors.lineStrong,
                inactiveTickColor = Color.Transparent
            )
        )
    }
}

/** To the nearest half: 8 or 8.5, never 8.0. */
internal fun Float.toHalves(): BigDecimal {
    val halves = (this * 2).roundToInt()
    return if (halves % 2 == 0) BigDecimal(halves / 2) else BigDecimal(halves).divide(BigDecimal(2))
}

internal fun ratingWords(rating: BigDecimal, locale: Locale): String =
    NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }.format(rating)

private const val HIGHEST = 10f
private const val RESTING = 5f

/** The half points between the two ends. */
private const val STEPS = 19
