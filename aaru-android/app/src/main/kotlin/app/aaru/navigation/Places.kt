package app.aaru.navigation

import androidx.navigation3.runtime.NavKey
import app.aaru.rules.MediaKind
import app.aaru.rules.NowGroup
import kotlinx.serialization.Serializable

/** The signed-in frame with its tabs, under whatever covers all of it. */
@Serializable
internal data object Tabs : NavKey

@Serializable
internal data object Search : NavKey

/** A tab's first screen. */
@Serializable
internal data class TabStart(val tab: AppTab) : NavKey

/** One Now group's page, in the Library tab. */
@Serializable
internal data class NowPage(val group: NowGroup, val kind: MediaKind?, val backlog: Boolean) : NavKey

/** A library item's own page, over whichever tab it was opened from. [id] is a UUID. */
@Serializable
internal data class TitlePage(val id: String) : NavKey
