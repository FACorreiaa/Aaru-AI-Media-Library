package app.aaru.navigation

import app.aaru.rules.AppLink
import app.aaru.rules.SiteLink
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What something outside the app asked for, kept until the app is there to open it. */
@Singleton
class LinkInbox @Inject constructor() {
    private val heldPlace = MutableStateFlow<AppLink?>(null)
    private val heldSite = MutableStateFlow<SiteLink?>(null)

    /** A place in the signed-in app. */
    val place: StateFlow<AppLink?> = heldPlace.asStateFlow()

    /** An invite or a share, which opens over whatever there is. */
    val site: StateFlow<SiteLink?> = heldSite.asStateFlow()

    /** The newest one of each counts. What is no link of Aaru's changes nothing. */
    fun take(uri: String?) {
        if (uri == null) return
        AppLink.of(uri)?.let(::open)
        SiteLink.of(uri)?.let { heldSite.value = it }
    }

    fun open(place: AppLink) {
        heldPlace.value = place
    }

    fun placeDone() {
        heldPlace.value = null
    }

    /** One that came after [link] stays. */
    fun siteDone(link: SiteLink) {
        heldSite.compareAndSet(link, null)
    }
}
