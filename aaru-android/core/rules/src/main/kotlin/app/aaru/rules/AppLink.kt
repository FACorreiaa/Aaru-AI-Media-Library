package app.aaru.rules

import java.util.UUID

/** A place in the signed-in app that something outside its screens leads to, as `aaru://` names it on every client. */
public sealed interface AppLink {
    public val uri: String

    /** A library item's own page. */
    public data class Title(val item: UUID) : AppLink {
        override val uri: String get() = "$TITLE$item"
    }

    /** One match or card, by the provider's id. */
    public data class Sport(val event: String) : AppLink {
        override val uri: String get() = "$SPORT$event"
    }

    public companion object {
        private const val TITLE = "aaru://title/"
        private const val SPORT = "aaru://sport/"
        private val eventId = Regex("[A-Za-z0-9_-]{1,64}")

        /** Null for anything else: any app can send one. */
        public fun of(uri: String): AppLink? = when {
            uri.startsWith(TITLE) -> title(uri)
            uri.startsWith(SPORT) -> uri.removePrefix(SPORT).takeIf(eventId::matches)?.let(::Sport)
            else -> null
        }

        private fun title(uri: String): Title? = try {
            // Java reads a UUID with parts too short as another one.
            Title(UUID.fromString(uri.removePrefix(TITLE))).takeIf { it.uri.equals(uri, ignoreCase = true) }
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
