package app.aaru.rules

import java.util.UUID

/** A place in the app that something outside its screens leads to, as `aaru://` names it on every client. */
public sealed interface AppLink {
    public val uri: String

    /** A library item's own page. */
    public data class Title(val item: UUID) : AppLink {
        override val uri: String get() = "$TITLE$item"
    }

    public companion object {
        private const val TITLE = "aaru://title/"

        /** Null for anything else: any app can send one. */
        public fun of(uri: String): AppLink? {
            if (!uri.startsWith(TITLE)) return null
            return try {
                // Java reads a UUID with parts too short as another one.
                Title(UUID.fromString(uri.removePrefix(TITLE))).takeIf { it.uri.equals(uri, ignoreCase = true) }
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }
}
