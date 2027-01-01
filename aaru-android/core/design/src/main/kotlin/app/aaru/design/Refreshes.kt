package app.aaru.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/** Pulling down reads it again. Only a pull shows the spinner, not a load that began by itself. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun Refreshes(loading: Boolean, onRefresh: () -> Unit, content: @Composable () -> Unit) {
    var pulled by remember { mutableStateOf(false) }
    if (!loading) pulled = false
    PullToRefreshBox(
        isRefreshing = pulled && loading,
        onRefresh = {
            pulled = true
            onRefresh()
        },
        modifier = Modifier.fillMaxSize()
    ) { content() }
}

@Composable
public fun Loading(): Unit = Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }

/** A message in the middle, which can still be pulled. */
@Composable
public fun Filling(content: @Composable ColumnScope.() -> Unit): Unit = Column(
    Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.Center,
    content = content
)
