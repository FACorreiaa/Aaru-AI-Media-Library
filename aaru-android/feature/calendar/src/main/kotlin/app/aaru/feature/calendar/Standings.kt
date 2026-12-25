package app.aaru.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.LoadFailed
import app.aaru.design.Muted
import app.aaru.design.OwlMessage
import app.aaru.shelf.failureWords

/** [content] when there is any, and else a whole page that says why not. */
@Composable
internal fun Standing.Page(
    on: CalendarCallbacks,
    empty: @Composable (filtered: Boolean) -> Unit,
    content: @Composable () -> Unit
) = when (this) {
    Standing.Full -> content()

    Standing.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }

    // It scrolls so that it can be pulled.
    is Standing.Failed -> Middle { NotLoaded(this@Page, on) }

    is Standing.Empty -> Middle { empty(filtered) }
}

@Composable
private fun Middle(content: @Composable () -> Unit) = Column(
    Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState()),
    Arrangement.Center,
    Alignment.CenterHorizontally
) { content() }

@Composable
internal fun NotLoaded(failed: Standing.Failed, on: CalendarCallbacks) =
    LoadFailed(stringResource(R.string.calendar_failed), failureWords(failed.why), on.onRefresh)

@Composable
internal fun EmptyWeek(filtered: Boolean, on: CalendarCallbacks) {
    if (filtered) {
        Filtered(stringResource(R.string.calendar_filtered), on)
    } else {
        OwlMessage(stringResource(R.string.calendar_empty_week), stringResource(R.string.calendar_empty_body)) {
            TextButton(on.to.onSearch) { Text(stringResource(R.string.calendar_search)) }
        }
    }
}

@Composable
internal fun Filtered(title: String, on: CalendarCallbacks) =
    OwlMessage(title, stringResource(R.string.calendar_filtered_body)) {
        TextButton(on.onClearFilters) { Text(stringResource(R.string.calendar_clear)) }
    }

/** A part of the calendar has nothing: a line, and what can be done about it. */
@Composable
internal fun EmptyPart(
    words: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {}
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(AaruSpace.large),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Muted(words, lines = 4)
        if (action != null) TextButton(onAction) { Text(action) }
    }
}

/** It covers what scrolls under it. */
@Composable
internal fun Heading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier
            .fillMaxWidth()
            .background(AaruTheme.colors.paper)
            .padding(horizontal = AaruSpace.large, vertical = AaruSpace.small)
            .semantics { heading() },
        color = AaruTheme.colors.accent,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold
    )
}
