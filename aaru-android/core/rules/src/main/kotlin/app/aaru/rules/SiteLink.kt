package app.aaru.rules

/** A link on Aaru's own site that opens over whatever the app shows. */
public sealed interface SiteLink {
    public val code: String

    /** A friend's invite (SOC-002). It waits for sign-in: accepting one needs an account. */
    public data class Invite(override val code: String) : SiteLink

    /**
     * Something a user shared (SHR-002), shown signed in or not.
     *
     * @property add saves the title once the page opens. Only a tap in Aaru asks for that, never the address.
     */
    public data class Share(override val code: String, val add: Boolean = false) : SiteLink

    public companion object {
        /** Null for anything else: any app can send one. */
        public fun of(uri: String): SiteLink? =
            InviteLinkCode.read(uri)?.let(::Invite) ?: ShareLinkCode.read(uri)?.let { Share(it) }
    }
}
