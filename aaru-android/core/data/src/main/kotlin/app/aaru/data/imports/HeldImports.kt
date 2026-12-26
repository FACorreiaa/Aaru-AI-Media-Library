package app.aaru.data.imports

import app.aaru.api.generated.models.ImportDetail
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.ImportRow
import app.aaru.rules.isWorking
import app.aaru.rules.with
import java.util.UUID

/**
 * The imports in memory.
 *
 * @property session counts the sign-ins. What was asked for in one is dropped when its answer comes in another.
 * @property details each import that was opened, with its rows.
 * @property settled the writes that ended either way. A read that began before the last one is too old.
 */
internal data class HeldImports(
    val session: Int = 0,
    val index: ImportsIndex = ImportsIndex(),
    val details: Map<UUID, ImportDetail> = emptyMap(),
    val settled: Int = 0
) {
    /** An opened import follows the index only while it is worked on: its plan comes with its rows, or not at all. */
    fun with(jobs: List<ImportJob>): HeldImports {
        val working = jobs.filter { it.isWorking }.associateBy { it.id }
        return copy(
            index = ImportsIndex(jobs),
            details = details.mapValues { (id, detail) -> working[id]?.let { detail.copy(job = it) } ?: detail }
        )
    }

    /** The import with some of its rows changed. */
    fun with(job: ImportJob, rows: List<ImportRow> = emptyList()): HeldImports {
        val detail = details[job.id]
        return copy(
            index = index.copy(jobs = index.jobs?.with(job)),
            details = if (detail == null) details else details + (job.id to detail.with(job, rows))
        )
    }

    fun with(detail: ImportDetail): HeldImports = copy(
        index = index.copy(jobs = index.jobs?.with(detail.job)),
        details = details + (detail.job.id to detail)
    )

    fun without(id: UUID): HeldImports =
        copy(index = index.copy(jobs = index.jobs?.filterNot { it.id == id }), details = details - id)

    /** A new one goes first, where the server puts it. */
    private fun List<ImportJob>.with(job: ImportJob) =
        if (any { it.id == job.id }) map { if (it.id == job.id) job else it } else listOf(job) + this
}
