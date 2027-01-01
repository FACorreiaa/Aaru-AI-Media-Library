package app.aaru.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import app.aaru.feature.settings.AccountRoute
import app.aaru.feature.settings.DeleteAccountRoute
import app.aaru.feature.settings.SharingRoute
import app.aaru.feature.settings.YourDataRoute

/** The account, what Aaru holds of it, and whether its AI provider may see that. */
internal fun EntryProviderScope<NavKey>.account(stack: NavBackStack<NavKey>) {
    entry<AccountPage> { AccountRoute({ stack.close() }, onDelete = { stack.open(DeleteAccountPage) }) }
    entry<DeleteAccountPage> { DeleteAccountRoute({ stack.close() }, onExport = { stack.open(YourDataPage) }) }
    entry<YourDataPage> { YourDataRoute({ stack.close() }, onSharing = { stack.open(SharingPage) }) }
    entry<SharingPage> { SharingRoute({ stack.close() }) }
}
