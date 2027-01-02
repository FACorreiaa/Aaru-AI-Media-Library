package app.aaru.feature.share

import java.util.UUID

/**
 * What a share link's page can do.
 *
 * @property onSignIn true to save the title after it.
 * @property onWeb opens an address in the browser.
 */
internal class ShareCallbacks(
    val onRetry: () -> Unit = {},
    val onAdd: () -> Unit = {},
    val onSignIn: (Boolean) -> Unit = {},
    val onTitle: (UUID) -> Unit = {},
    val onEvent: (String) -> Unit = {},
    val onWeb: (String) -> Unit = {}
)

/** What an invite's page can do. [onAccept] takes the handle that was typed. */
internal class InviteCallbacks(
    val onRetry: () -> Unit = {},
    val onAddTitle: (Boolean) -> Unit = {},
    val onAccept: (String) -> Unit = {},
    val onClose: () -> Unit = {}
)
