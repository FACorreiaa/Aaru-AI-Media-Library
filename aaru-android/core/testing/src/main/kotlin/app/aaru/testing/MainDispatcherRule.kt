package app.aaru.testing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/** Puts [dispatcher] in place of the main thread, which `viewModelScope` runs on. */
@OptIn(ExperimentalCoroutinesApi::class)
public class MainDispatcherRule(public val dispatcher: TestDispatcher = UnconfinedTestDispatcher()) : TestWatcher() {
    override fun starting(description: Description): Unit = Dispatchers.setMain(dispatcher)

    override fun finished(description: Description): Unit = Dispatchers.resetMain()
}
