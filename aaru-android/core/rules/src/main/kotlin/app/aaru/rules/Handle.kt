package app.aaru.rules

import app.aaru.api.generated.models.SocialUser

/** The name friends find a user by. Whether it is taken is the server's to say. */
public object Handle {
    private val allowed = Regex("[a-z0-9_]{3,20}")

    /** As the server stores it: trimmed, lowercase, without the @ in front. */
    public fun normalized(typed: String): String = typed.trim().lowercase().removePrefix("@")

    public fun isWellFormed(typed: String): Boolean = allowed.matches(normalized(typed))
}

/** How a sentence names somebody: their name, or their handle while they have none. */
public val SocialUser.called: String get() = displayName?.trim()?.ifEmpty { null } ?: "@$handle"
