package app.aaru.feature.share

import app.aaru.api.generated.models.Concert
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.InvitePreview
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.ShareKind
import app.aaru.api.generated.models.SharePreview
import app.aaru.api.generated.models.ShareSender
import app.aaru.api.generated.models.SharedRoadmap
import app.aaru.api.generated.models.SocialUser
import app.aaru.api.generated.models.SportEvent
import app.aaru.api.generated.models.SportEventStatus
import app.aaru.api.generated.models.TitleDetail
import app.aaru.api.generated.models.TitleSummary
import java.time.OffsetDateTime
import java.util.UUID

internal val ana = SocialUser(UUID(0, 1), "ana", displayName = "Ana Sousa")
internal val arrival = TitleDetail(
    UUID(0, 2),
    MediaType.movie,
    "Arrival",
    isAnime = false,
    ids = ExternalIds(tmdb = "329865"),
    year = 2016,
    synopsis = "Twelve ships appear around the world, and a linguist is asked to find out what they came for."
)
internal val derby =
    SportEvent("902", "Soccer", "Arsenal vs Chelsea", "2027-01-09", SportEventStatus.scheduled, isFavorite = false)
internal val lorde = Concert("E2", "Lorde", listOf("Lorde"), "2027-01-09", "https://www.ticketmaster.pt/event/E2")

internal val sharedTitle = SharePreview(ShareKind.title, unavailable = false, title = arrival)
internal val sharedByAna = sharedTitle.copy(from = ShareSender(ana, note = "The end of this one!"))
internal val sharedMatch = SharePreview(ShareKind.sportEvent, unavailable = false, sportEvent = derby)
internal val sharedConcert = SharePreview(ShareKind.concert, unavailable = false, concert = lorde)
internal val sharedList =
    SharePreview(ShareKind.list, unavailable = false, list = SharedRoadmap("Dune, in order", emptyList()))

internal val dune = TitleSummary(UUID(0, 3), MediaType.book, "Dune", isAnime = false, ids = ExternalIds())
internal val invitation = InvitePreview(ana, OffsetDateTime.parse("2027-01-16T10:00:00Z"), title = dune)

internal fun entry(title: TitleDetail, status: LibraryStatus = LibraryStatus.wishlist) = LibraryEntry(
    id = UUID(0, 7),
    title = TitleSummary(title.id, title.type, title.title, title.isAnime, title.ids),
    status = status,
    isOwned = false,
    addedAt = OffsetDateTime.parse("2027-01-02T10:00:00Z"),
    updatedAt = OffsetDateTime.parse("2027-01-02T10:00:00Z"),
    inBacklog = false
)
