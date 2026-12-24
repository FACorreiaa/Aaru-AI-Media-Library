package app.aaru.design

import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.runtime.Composable

/** One item across every column. */
public fun LazyGridScope.whole(key: String, content: @Composable LazyGridItemScope.() -> Unit): Unit =
    item(key, span = { GridItemSpan(maxLineSpan) }, contentType = key, content = content)
