package app.aaru.feature.firstrun

import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.rules.Onboarding
import app.aaru.rules.Onboarding.Kind
import app.aaru.rules.hit
import app.aaru.rules.isCapture
import app.aaru.rules.isImported
import app.aaru.rules.isListens
import app.aaru.rules.isWorking
import app.aaru.rules.kind
import java.math.BigDecimal

/** Where the account's imports stand. Captures and listening histories fill no library, so they do not count. */
internal enum class ImportProgress { None, Matching, Waiting, Landed }

private val List<ImportJob>.histories get() = filter { !it.isCapture && !it.isListens }

internal fun importProgress(jobs: List<ImportJob>): ImportProgress {
    val states = jobs.histories
    return when {
        states.any { it.isWorking } -> ImportProgress.Matching
        states.any { it.state == ImportJob.State.planned } -> ImportProgress.Waiting
        states.any { it.isImported } -> ImportProgress.Landed
        else -> ImportProgress.None
    }
}

/** An import from before, which the first screen names: who left with a plan open must not find the flow silent on it. */
internal data class StartedImport(val job: ImportJob, val stands: Stands) {
    enum class Stands { Waiting, Matching, Landed }
}

/** What waits for the user comes first, then what still matches, then what landed; the newest of each. */
internal fun startedImport(jobs: List<ImportJob>): StartedImport? {
    val newest = jobs.histories.sortedByDescending { it.createdAt }
    return newest.find { it.state == ImportJob.State.planned }?.let { StartedImport(it, StartedImport.Stands.Waiting) }
        ?: newest.find { it.isWorking }?.let { StartedImport(it, StartedImport.Stands.Matching) }
        ?: newest.find { it.isImported }?.let { StartedImport(it, StartedImport.Stands.Landed) }
}

/** What the library holds after the import: every title as the steps read it, and the [favorites] to star from. */
internal data class Brought(val picks: List<Onboarding.Pick> = emptyList(), val favorites: List<Pick> = emptyList())

/**
 * The finished titles come best first: rated before not and higher before lower, then the last finished, then by
 * name, a few dozen of a kind. When a title was changed says nothing right after an import.
 */
internal fun brought(entries: List<LibraryEntry>): Brought {
    val known = entries.mapNotNull { entry -> entry.title.hit.kind?.let { entry to Kind.of(it) } }
    val best = compareByDescending<Pair<LibraryEntry, Kind>, BigDecimal?>(nullsFirst()) { it.first.rating }
        .thenByDescending(nullsFirst()) { it.first.finishedAt }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.first.title.title }
    return Brought(
        picks = known.map { (entry, kind) -> Onboarding.Pick(kind, entry.status) },
        favorites = known.filter { it.first.status == LibraryStatus.finished }.sortedWith(best)
            .groupBy { it.second }.values
            .flatMap { it.take(MOST_OF_A_KIND) }
            .map { (entry, kind) -> Pick(entry.title.hit, kind, entry.status, saved = entry.title.id) }
    )
}

private const val MOST_OF_A_KIND = 30
