package app.aaru.rules

import app.aaru.api.generated.models.BookProgress
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.TitleSummary
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

internal val epoch: OffsetDateTime = OffsetDateTime.parse("2026-12-01T00:00:00Z")

/** A library item with only what a test is about. [changed] is in days after [epoch]. */
internal fun entry(
    title: String,
    type: MediaType = MediaType.show,
    status: LibraryStatus = LibraryStatus.inProgress,
    changed: Long = 0,
    more: LibraryEntry.() -> LibraryEntry = { this }
): LibraryEntry = LibraryEntry(
    id = UUID.nameUUIDFromBytes(title.toByteArray()),
    title = TitleSummary(UUID.randomUUID(), type, title, isAnime = false, ids = ExternalIds()),
    status = status,
    isOwned = false,
    addedAt = epoch,
    updatedAt = epoch.plusDays(changed),
    inBacklog = false
).more()

internal fun LibraryEntry.about(change: TitleSummary.() -> TitleSummary) = copy(title = title.change())

internal fun percent(value: String) = BookProgress(percent = BigDecimal(value))
