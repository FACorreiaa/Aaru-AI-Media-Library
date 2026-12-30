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

/** What goes with the account, the way to keep a copy first, and the button, which asks first. */
@Composable
public fun DeleteAccountRoute(onBack: () -> Unit, onExport: () -> Unit, modifier: Modifier = Modifier) {
    val model = hiltViewModel<DeleteAccountViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    DeleteAccountScreen(
        state,
        remember(model, onBack, onExport) {
            DeleteAccountCallbacks(onBack, onExport, model::delete, model::signInAgain)
        },
        modifier
    )
}

@Composable
internal fun DeleteAccountScreen(state: DeleteAccountState, on: DeleteAccountCallbacks, modifier: Modifier = Modifier) {
    var asks by rememberSaveable { mutableStateOf(false) }
    val danger = AaruTheme.colors.danger
    SettingsPage(stringResource(R.string.delete_account), on.onBack, modifier) {
        PageNote(stringResource(R.string.delete_body), color = AaruTheme.colors.ink)
        DoesRow(stringResource(R.string.delete_export), on.onExport)
        DoesRow(
            stringResource(R.string.delete_account),
            onClick = { asks = true },
            color = danger,
            working = state == DeleteAccountState.Deleting
        )
        when (state) {
            DeleteAccountState.Ready, DeleteAccountState.Deleting -> Unit

            DeleteAccountState.SignInAgain -> {
                PageNote(stringResource(R.string.delete_too_old), color = danger, isNews = true)
                DoesRow(stringResource(R.string.sign_in_again), on.onSignInAgain)
            }

            is DeleteAccountState.Failed -> PageNote(
                whyNot(stringResource(R.string.delete_failed), state.why),
                color = danger,
                isNews = true
            )
        }
    }
    if (asks) {
        AskDialog(
            title = stringResource(R.string.delete_ask),
            body = stringResource(R.string.delete_forever),
            yes = stringResource(R.string.delete_confirm),
            no = stringResource(R.string.delete_keep),
            onYes = {
                asks = false
                on.onDelete()
            },
            onNo = { asks = false }
        )
    }
}
