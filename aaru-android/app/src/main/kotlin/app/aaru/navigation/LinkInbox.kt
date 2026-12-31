package app.aaru.navigation

import app.aaru.rules.AppLink
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The place something outside the app asked for, kept until the app is there to open it. */
@Singleton
class LinkInbox @Inject constructor() {
    private val held = MutableStateFlow<AppLink?>(null)

    val waiting: StateFlow<AppLink?> = held.asStateFlow()

    /** The newest one counts. What is no link of Aaru's changes nothing. */
    fun take(uri: String?) {
        held.value = AppLink.of(uri ?: return) ?: return
    }

    fun done() {
        held.value = null
    }
}
