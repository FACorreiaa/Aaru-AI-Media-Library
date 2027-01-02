package app.aaru.rules

import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.ContinueEntry
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.TitleSummary
import app.aaru.api.generated.models.TonightPick
import java.time.OffsetDateTime
import java.util.UUID

/** The web's own cases for Home (`aaru-client/src/lib/home/tonight.test.ts`), so the clients agree. */
internal fun item(n: Int) = UUID(0, n.toLong())

internal fun show(n: Int) = TitleSummary(UUID(1, n.toLong()), MediaType.show, "Show $n", false, ExternalIds())

internal fun continuing(n: Int) = ContinueEntry(
    libraryItemId = item(n),
    title = show(n),
    next = EpisodeRef(4, 3),
    remainingCount = 3,
    remainingMinutes = 140,
    isFinale = false,
    nextName = "Hello",
    nextRuntimeMinutes = 47
)

internal fun airing(n: Int, at: String, known: Boolean = true, watched: Boolean = false) =
    CalendarEntry(item(n), show(n), 2, 5, OffsetDateTime.parse(at), known, watched, CalendarEntry.Kind.regular)

internal fun ranked(n: Int, kind: TonightPick.Kind = TonightPick.Kind.`continue`) =
    TonightPick(item(n), show(n), kind, false, "52 min · 3 left", EpisodeRef(4, 3), "Hello", minutes = 52)
