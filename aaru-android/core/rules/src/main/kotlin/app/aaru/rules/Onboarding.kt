package app.aaru.rules

import app.aaru.api.generated.models.LibraryStatus

/**
 * A new account's first run (ONB-001, DESIGN.md §0a): the pure part. The status a tap on a poster
 * moves to, and which screens the flow shows. The same cases are in aaru-core's `Onboarding` and
 * `aaru-client/src/lib/onboarding/model.ts`; the three must not diverge in meaning.
 */
public object Onboarding {
    /**
     * The six kinds a first run asks about, in Library's order: the order of the picker screens.
     * Anime is its own kind here although the catalog calls it a show or a film.
     */
    public enum class Kind {
        Film,
        Show,
        Anime,
        Manga,
        Book,
        Album;

        /** A film or an album is seen or heard in one go, so its cycle has no Watching or Listening. */
        internal val hasInProgress: Boolean get() = this != Film && this != Album

        /** Airing alerts follow shows and anime alone. */
        internal val airs: Boolean get() = this == Show || this == Anime

        /** The same kind, as the library is browsed by it. */
        public val media: MediaKind
            get() = when (this) {
                Film -> MediaKind.Film
                Show -> MediaKind.Show
                Anime -> MediaKind.Anime
                Manga -> MediaKind.Manga
                Book -> MediaKind.Book
                Album -> MediaKind.Music
            }

        public companion object {
            public fun of(media: MediaKind): Kind = entries.first { it.media == media }
        }
    }

    /** The two ways on from the first screen: pick titles from rows, or bring a history in. */
    public enum class Path { Picks, History }

    /** One screen of the flow. */
    public sealed interface Step {
        /** "What do you keep?": the kinds. */
        public data object Kinds : Step

        /** "Pick shows you watch", one per chosen kind. */
        public data class Pick(val kind: Kind) : Step

        /** "Bring your history": the import, in place of the pickers. */
        public data object History : Step

        /** The finished picks, to star. */
        public data object Favorites : Step

        /** "More from what you picked": relation data, never a recommendation. */
        public data object Related : Step

        /** "Never miss a new episode". */
        public data object Notifications : Step
    }

    /** One pick as the step list reads it: its kind and the status it carries. */
    public data class Pick(val kind: Kind, val status: LibraryStatus)

    /**
     * The status one tap on a poster moves to. The first tap says you have watched, read or heard
     * it; the next go through Watching / Reading (where the kind has it) and Plan to…, then off
     * (null). A status the cycle does not hold (on hold or dropped, from the menu) starts it over.
     */
    public fun nextStatus(current: LibraryStatus?, kind: Kind): LibraryStatus? = when (current) {
        LibraryStatus.finished -> if (kind.hasInProgress) LibraryStatus.inProgress else LibraryStatus.wishlist
        LibraryStatus.inProgress -> if (kind.hasInProgress) LibraryStatus.wishlist else LibraryStatus.finished
        LibraryStatus.wishlist -> null
        LibraryStatus.onHold, LibraryStatus.dropped, null -> LibraryStatus.finished
    }

    /**
     * The screens, in order. Pickers follow Library's kind order whatever order the kinds were
     * chosen in; favorites need a finished pick, related titles a non-empty answer, and the alerts
     * screen a show or anime in progress and a device that can take push.
     *
     * On the history path the import takes the pickers' place and [picks] is what the library holds
     * once it is back: an import writes nothing until its plan is approved, so favorites and alerts
     * follow only what has landed. There are no related titles on that path.
     */
    public fun steps(
        kinds: Collection<Kind>,
        picks: Collection<Pick>,
        hasRelated: Boolean,
        pushSupported: Boolean,
        path: Path = Path.Picks
    ): List<Step> = buildList {
        add(Step.Kinds)
        when (path) {
            Path.Picks -> Kind.entries.filter(kinds::contains).mapTo(this) { Step.Pick(it) }
            Path.History -> add(Step.History)
        }
        if (picks.any { it.status == LibraryStatus.finished }) add(Step.Favorites)
        if (hasRelated && path == Path.Picks) add(Step.Related)
        if (pushSupported && picks.any { it.kind.airs && it.status == LibraryStatus.inProgress }) {
            add(Step.Notifications)
        }
    }
}
