package app.aaru.feature.settings

/** What the user can do on Delete account. The empty defaults are for previews and pictures. */
internal class DeleteAccountCallbacks(
    val onBack: () -> Unit = {},
    val onExport: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onSignInAgain: () -> Unit = {}
)
