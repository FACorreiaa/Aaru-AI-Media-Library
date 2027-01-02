package app.aaru.design

import java.util.UUID

/**
 * Where the user is when they ask: [screen] is a name the server knows, such as `home` or `title`. [aloud]: they
 * held the owl, to talk at once. [question] is asked for them as the card opens.
 */
public data class AskedFrom(
    val screen: String,
    val title: UUID? = null,
    val aloud: Boolean = false,
    val question: String? = null
)
