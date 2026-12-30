package app.aaru.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.design.AaruTheme
import app.aaru.design.R as Design

/** Signing out, here or everywhere else, and the way to delete the account. */
@Composable
public fun AccountRoute(onBack: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val model = hiltViewModel<AccountViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    AccountScreen(
        state,
        remember(model, onBack, onDelete) {
            AccountCallbacks(onBack, model::signOut, model::signOutOthers, onDelete)
        },
        modifier
    )
}

@Composable
internal fun AccountScreen(state: AccountState, on: AccountCallbacks, modifier: Modifier = Modifier) {
    var asks by rememberSaveable { mutableStateOf(false) }
    SettingsPage(stringResource(R.string.account), on.onBack, modifier) {
        DoesRow(stringResource(R.string.sign_out), on.onSignOut, working = state.signingOut)
        DoesRow(
            stringResource(R.string.others_sign_out),
            onClick = { asks = true },
            working = state.others == OtherDevices.SigningOut
        )
        when (val others = state.others) {
            OtherDevices.Untouched, OtherDevices.SigningOut -> Unit

            OtherDevices.SignedOut -> PageNote(stringResource(R.string.others_done), isNews = true)

            is OtherDevices.Failed -> PageNote(
                whyNot(stringResource(R.string.others_failed), others.why),
                color = AaruTheme.colors.danger,
                isNews = true
            )
        }
        DoesRow(stringResource(R.string.delete_account), on.onDelete, color = AaruTheme.colors.danger)
    }
    if (asks) {
        AskDialog(
            title = stringResource(R.string.others_ask),
            body = stringResource(R.string.others_body),
            yes = stringResource(R.string.others_confirm),
            no = stringResource(Design.string.cancel),
            onYes = {
                asks = false
                on.onSignOutOthers()
            },
            onNo = { asks = false }
        )
    }
}
