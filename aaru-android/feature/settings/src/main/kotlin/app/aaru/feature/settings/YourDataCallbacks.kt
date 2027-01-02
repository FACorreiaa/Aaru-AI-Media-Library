package app.aaru.feature.settings

import app.aaru.data.account.ExportFormat

/** What the user can do on Your data. The empty defaults are for previews and pictures. */
internal class YourDataCallbacks(
    val onBack: () -> Unit = {},
    val onExport: (ExportFormat) -> Unit = {},
    val onSharing: () -> Unit = {},
    val onChats: () -> Unit = {},
    val onDeleteChats: () -> Unit = {}
)
