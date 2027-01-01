package app.aaru.feature.assistant

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow

/**
 * Stays on the last line while an answer is written, until the user scrolls up; back at the end, or with another
 * question ([turns]), it follows again. Words that grow and a keyboard that opens also leave something below,
 * and that is followed: only a move with nothing resized is the user's.
 */
@Composable
internal fun rememberPinnedScroll(turns: Int): ScrollState {
    val scroll = rememberScrollState()
    LaunchedEffect(scroll, turns) {
        var pinned = true
        var last = -1 to -1
        snapshotFlow { scroll.value to scroll.maxValue }.collect { now ->
            val (at, end) = now
            when {
                end != last.second -> if (pinned) scroll.scrollTo(end)
                at >= end - NEARLY -> pinned = true
                at < last.first -> pinned = false
            }
            last = now
        }
    }
    return scroll
}

/** In pixels: a line that is nearly in view counts as read. */
private const val NEARLY = 48
