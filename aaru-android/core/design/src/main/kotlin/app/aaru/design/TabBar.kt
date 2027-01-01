package app.aaru.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** What the account button opens. */
public class AccountDoor(public val onSettings: () -> Unit = {}, public val onSignOut: () -> Unit = {})

/** Null where nobody is signed in, and in pictures of one page. */
public val LocalAccountDoor: ProvidableCompositionLocal<AccountDoor?> = compositionLocalOf { null }

/**
 * The top of each of the four tabs: its name, the owl and the account, and nothing else (FLD-004). A tab's own
 * controls go in a [BarRow] under it. [screen] is what the assistant is told it was asked from.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun TabBar(title: String, screen: String, modifier: Modifier = Modifier) {
    TopAppBar(
        title = {
            Text(
                title,
                Modifier.semantics { heading() },
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        modifier = modifier,
        actions = {
            AskAaruButton(screen)
            AccountButton()
        },
        windowInsets = WindowInsets.statusBars,
        colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = AaruTheme.colors.paper)
    )
}

/** What is about the user rather than about a title. */
@Composable
private fun AccountButton() {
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

/** A tab's own controls, under its [TabBar]. Large text takes them over more than one line. */
@Composable
public fun BarRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FlowRow(
        modifier
            .fillMaxWidth()
            .padding(horizontal = AaruSpace.large, vertical = AaruSpace.xsmall),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
        itemVerticalAlignment = Alignment.CenterVertically
    ) { content() }
}

/** Search, over the foot of Tonight and of Explore. What scrolls under it ends [CLEAR_OF_SEARCH] early. */
@Composable
public fun SearchButton(name: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FloatingActionButton(
        onClick,
        modifier,
        shape = MaterialTheme.shapes.large,
        containerColor = AaruTheme.colors.accent,
        contentColor = AaruTheme.colors.onAccent
    ) { Icon(painterResource(R.drawable.ic_search), name) }
}

/** The button, and the space around it. */
public val CLEAR_OF_SEARCH: Dp = 88.dp
