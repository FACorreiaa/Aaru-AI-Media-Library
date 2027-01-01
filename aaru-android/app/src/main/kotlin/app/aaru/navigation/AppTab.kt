package app.aaru.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import app.aaru.R

/**
 * The top-level places, in the order the Apple app has them on a phone (`AppTab` in
 * `aaru-ios/Aaru/Navigation/AppRouter.swift`): Tonight, Library,
 * Calendar, Explore. The two that were renamed keep their names in code (FLD-004).
 */
enum class AppTab(@param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    Home(R.string.tab_home, R.drawable.ic_tab_home),
    Library(R.string.tab_library, R.drawable.ic_tab_library),
    Calendar(R.string.tab_calendar, R.drawable.ic_tab_calendar),
    Discover(R.string.tab_discover, R.drawable.ic_tab_discover)
}
