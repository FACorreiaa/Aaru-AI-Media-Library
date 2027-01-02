package app.aaru.rules

/** The name friends find a user by. Whether it is taken is the server's to say. */
public object Handle {
    private val allowed = Regex("[a-z0-9_]{3,20}")

    /** As the server stores it: trimmed, lowercase, without the @ in front. */
    public fun normalized(typed: String): String = typed.trim().lowercase().removePrefix("@")

    public fun isWellFormed(typed: String): Boolean = allowed.matches(normalized(typed))
}
