package app.aaru.design

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource

/** What the account button opens. */
public class AccountDoor(public val onSettings: () -> Unit = {}, public val onSignOut: () -> Unit = {})

/** Null where nobody is signed in, and in pictures of one page. */
public val LocalAccountDoor: ProvidableCompositionLocal<AccountDoor?> = compositionLocalOf { null }

/** What is about the user rather than about a title. */
@Composable
internal fun AccountButton() {
    val door = LocalAccountDoor.current ?: return
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) {
            Icon(painterResource(R.drawable.ic_account), stringResource(R.string.your_account))
        }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.settings)) },
                onClick = {
                    open = false
                    door.onSettings()
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.sign_out_ask)) },
                onClick = {
                    open = false
                    door.onSignOut()
                }
            )
        }
    }
}
