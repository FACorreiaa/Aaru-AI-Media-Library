package app.aaru.feature.sports

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.aaru.design.StaysAtStart

/**
 * A list that is read again while it is on screen. At its top it shows what comes [first], so a followed team's
 * league that arrives above the others is seen.
 */
@Composable
internal fun FromTheTop(first: Any?, modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) {
    val list = rememberLazyListState()
    StaysAtStart(list, first)
    LazyColumn(modifier.fillMaxSize(), list, content = content)
}
