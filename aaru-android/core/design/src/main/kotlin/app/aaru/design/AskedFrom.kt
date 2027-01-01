package app.aaru.design

import java.util.UUID

/** Where the user is when they ask: [screen] is a name the server knows, such as `home` or `title`. */
public data class AskedFrom(val screen: String, val title: UUID? = null)
