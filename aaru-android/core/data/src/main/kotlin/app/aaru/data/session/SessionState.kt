package app.aaru.data.session

/** What the UI routes on. */
public sealed interface SessionState {
    /** The stored session is still being read: show nothing yet, neither Welcome nor the app. */
    public data object Loading : SessionState

    /** [endedByServer]: the server refused the session (a 401), not the user, and Welcome says so. */
    public data class SignedOut(val endedByServer: Boolean = false) : SessionState

    public data object SignedIn : SessionState
}

/** Something that holds the signed-in user's data. A signed-out device keeps none of it. */
public fun interface SessionScoped {
    /** Forgets everything of the last user's. Called once for each session that ends, and when the app opens signed out. */
    public fun reset()
}
