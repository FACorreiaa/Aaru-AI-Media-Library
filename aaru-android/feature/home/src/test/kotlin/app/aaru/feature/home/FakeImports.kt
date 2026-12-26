package app.aaru.feature.home

import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.ImportStats
import app.aaru.data.imports.ImportStart
import app.aaru.data.imports.Imports
import app.aaru.data.imports.ImportsIndex
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeImports(vararg jobs: ImportJob) : Imports {
    override val index = MutableStateFlow(ImportsIndex(jobs.toList()))
    var watches = 0

    override suspend fun refresh() = Unit

    override suspend fun watch() {
        watches += 1
    }

    override suspend fun settled(id: UUID) = error("not from here")

    override suspend fun start(start: ImportStart) = error("not from here")
}

private val at = OffsetDateTime.parse("2026-12-24T09:00:00Z")

internal val ratings = ImportJob(
    UUID(9, 1),
    ImportJob.Source.imdbCsv,
    ImportJob.State.running,
    ImportStats(0, 0, 0, 0),
    at,
    at,
    rowsTotal = 2_001,
    rowsMatched = 840,
    filename = "ratings.csv"
)
