package app.aaru.navigation

import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import app.aaru.feature.settings.AccountRoute
import app.aaru.feature.settings.DeleteAccountRoute
import app.aaru.feature.settings.SettingsPlaces
import app.aaru.feature.settings.SettingsScreen
import app.aaru.feature.settings.SharingRoute
import app.aaru.feature.settings.YourDataRoute

/** Settings, the account, what Aaru holds of it, and whether its AI provider may see that. */
internal fun EntryProviderScope<NavKey>.account(stack: NavBackStack<NavKey>, modifier: Modifier = Modifier) {
    val close = { stack.close() }
    entry<SettingsHome> {
        SettingsScreen(
            SettingsPlaces(
                close,
                onImport = { stack.open(ImportsPage) },
                onData = { stack.open(YourDataPage) },
                onAccount = { stack.open(AccountPage) }
            ),
            modifier
        )
    }
    entry<AccountPage> { AccountRoute(close, onDelete = { stack.open(DeleteAccountPage) }, modifier) }
    entry<DeleteAccountPage> { DeleteAccountRoute(close, onExport = { stack.open(YourDataPage) }, modifier) }
    entry<YourDataPage> { YourDataRoute(close, onSharing = { stack.open(SharingPage) }, modifier) }
    entry<SharingPage> { SharingRoute(close, modifier) }
}
