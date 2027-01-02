package app.aaru.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.aaru.design.AccountDoor
import app.aaru.design.LocalAccountDoor
import app.aaru.design.R as Design

/**
 * Gives the tabs in [content] the account button. It belongs inside a page of the signed-in app, so that its view
 * model goes with the session.
 */
@Composable
public fun AccountHost(onSettings: () -> Unit, content: @Composable () -> Unit) {
    val model = hiltViewModel<AccountViewModel>()
    AccountMenu(onSettings, model::signOut, content)
}

/** Signing out asks first: it is one tap from every tab. */
@Composable
internal fun AccountMenu(onSettings: () -> Unit, onSignOut: () -> Unit, content: @Composable () -> Unit) {
    var asks by rememberSaveable { mutableStateOf(false) }
    val settings by rememberUpdatedState(onSettings)
    val door = remember { AccountDoor({ settings() }, { asks = true }) }
    CompositionLocalProvider(LocalAccountDoor provides door, content = content)
    if (asks) {
        AskDialog(
            title = stringResource(R.string.sign_out_title),
            body = stringResource(R.string.sign_out_body),
            yes = stringResource(R.string.sign_out),
            no = stringResource(Design.string.cancel),
            onYes = {
                asks = false
                onSignOut()
            },
            onNo = { asks = false }
        )
    }
}
