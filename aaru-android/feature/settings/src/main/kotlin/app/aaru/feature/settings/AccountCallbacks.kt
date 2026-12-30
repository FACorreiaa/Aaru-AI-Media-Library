package app.aaru.feature.settings

/** What the user can do on Account. The empty defaults are for previews and pictures. */
internal class AccountCallbacks(
    val onBack: () -> Unit = {},
    val onSignOut: () -> Unit = {},
    val onSignOutOthers: () -> Unit = {},
    val onDelete: () -> Unit = {}
)
