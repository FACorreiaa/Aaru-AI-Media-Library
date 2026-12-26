package app.aaru.feature.search

import app.aaru.data.imports.ImportPlans
import app.aaru.data.library.Library
import app.aaru.data.lists.ListPages
import app.aaru.rules.MediaKind
import java.util.UUID
import javax.inject.Inject

/** What a title is searched for. */
public sealed interface SearchPurpose {
    /** To add it to the library, or to a list of the user's choice. */
    public data object Library : SearchPurpose

    /** To add it to the list [id]. */
    public data class List(val id: UUID) : SearchPurpose

    /**
     * To say which title the [row] of the import [id] means (IMP-011). What the row says of it, a [title], [year]
     * and [kind], is what is searched for first.
     */
    public data class Import(
        val id: UUID,
        val row: Int,
        val title: String,
        val year: Int? = null,
        val kind: MediaKind? = null
    ) : SearchPurpose
}

/** Where what is found can go. */
internal class Destinations @Inject constructor(val library: Library, val lists: ListPages, val imports: ImportPlans)
