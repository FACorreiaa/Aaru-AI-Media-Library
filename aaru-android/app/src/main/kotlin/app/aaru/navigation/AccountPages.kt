package app.aaru.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import app.aaru.feature.assistant.ChatsRoute
import app.aaru.feature.assistant.StoredChatRoute
import app.aaru.feature.settings.AccountRoute
import app.aaru.feature.settings.DeleteAccountRoute
import app.aaru.feature.settings.SharingRoute
import app.aaru.feature.settings.YourDataRoute
import java.util.UUID

/** The account, what Aaru holds of it, the chats with Aaru among that, and whether its AI provider may see that. */
internal fun EntryProviderScope<NavKey>.account(stack: NavBackStack<NavKey>) {
    entry<AccountPage> { AccountRoute({ stack.close() }, onDelete = { stack.open(DeleteAccountPage) }) }
    entry<DeleteAccountPage> { DeleteAccountRoute({ stack.close() }, onExport = { stack.open(YourDataPage) }) }
    entry<YourDataPage> {
        YourDataRoute(
            onBack = { stack.close() },
            onSharing = { stack.open(SharingPage) },
            onChats = { stack.open(ChatsPage) }
        )
    }
    entry<ChatsPage> { ChatsRoute({ stack.close() }, onOpen = { stack.open(StoredChatPage(it.toString())) }) }
    entry<StoredChatPage> { (id) ->
        StoredChatRoute(UUID.fromString(id), { stack.close() }, onImport = { stack.openImport(it) })
    }
    entry<SharingPage> { SharingRoute({ stack.close() }) }
}
