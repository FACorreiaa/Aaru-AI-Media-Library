package app.aaru.rules

import java.net.URI
import java.net.URISyntaxException

/**
 * A share link (SHR-002): `https://aaruapp.com/s/{code}`. The app claims that path, so this decides
 * which links open its share sheet instead of the web page.
 */
public object ShareLinkCode {
    public val hosts: Set<String> = setOf("aaruapp.com", "www.aaruapp.com", "beta.aaruapp.com")

    /** The link's code, or null for anything that is not a share link on Aaru's own hosts. */
    public fun read(link: String): String? = codeUnder("s", link)
}

/** A friend invite (SOC-002): `https://aaruapp.com/i/{code}`. */
public object InviteLinkCode {
    /** The link's code, or null for anything that is not an invite on Aaru's own hosts. */
    public fun read(link: String): String? = codeUnder("i", link)
}

private val linkCode = Regex("[A-Za-z0-9]{1,32}")

private fun codeUnder(path: String, link: String): String? {
    val parts = parse(link)
        ?.takeIf { it.scheme == "https" && it.host in ShareLinkCode.hosts }
        ?.path
        ?.split('/')
        ?.filter { it.isNotEmpty() }
        .orEmpty()
    return parts.lastOrNull()?.takeIf { parts.size == 2 && parts.first() == path && linkCode.matches(it) }
}

private fun parse(link: String): URI? = try {
    URI(link)
} catch (_: URISyntaxException) {
    null
}

/** Saving a shared title on the way back from sign-in: once, and only when it is not theirs yet. */
public object ShareAutoAdd {
    public fun should(
        add: Boolean,
        signedIn: Boolean,
        isTitle: Boolean,
        unavailable: Boolean,
        alreadyInLibrary: Boolean
    ): Boolean = add && signedIn && isTitle && !unavailable && !alreadyInLibrary
}

/**
 * What a share link's sheet does when its preview did not load. Only an unknown code (404) says the
 * link doesn't work; offline, rate-limited or a server error offers a retry, and a failed reload
 * after a save keeps the card already on screen.
 */
public enum class ShareLoadFailure {
    Missing,
    Retry,
    Keep;

    public companion object {
        private const val NOT_FOUND = 404

        /** [status] is the HTTP status, null when the request never got an answer. */
        public fun after(status: Int?, showingContent: Boolean): ShareLoadFailure = when {
            showingContent -> Keep
            status == NOT_FOUND -> Missing
            else -> Retry
        }
    }
}
