package app.aaru.design

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

/**
 * Shows what comes [first] when the list is at its start. A list holds on to the item it shows first, so
 * anything put before that one would be out of sight. A list scrolled further, or put back there, stays.
 */
@Composable
public fun StaysAtStart(list: LazyListState, first: Any?) {
    // Runs before the new items are laid out, while the list still says where it was.
    DisposableEffect(list, first) {
        if (list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0) list.requestScrollToItem(0)
        onDispose { }
    }
}
