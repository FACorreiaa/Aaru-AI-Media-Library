package app.aaru.widgets

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.ContinueEntry
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.StreakDayState
import app.aaru.api.generated.models.StreakState
import app.aaru.api.generated.models.TitleSummary
import app.aaru.data.widgets.WidgetSnapshot
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.util.UUID
import org.robolectric.Shadows.shadowOf

/** A Wednesday afternoon. */
internal val now: ZonedDateTime = ZonedDateTime.parse("2026-10-21T15:00:00+01:00[Europe/Lisbon]")

private fun title(n: Int, name: String, type: MediaType, network: String? = null, byline: String? = null) =
    TitleSummary(
        UUID(1, n.toLong()),
        type,
        name,
        false,
        ExternalIds(),
        network = network,
        byline = byline,
        posterUrl = "https://example.com/$n.jpg"
    )

internal fun card(n: Int, name: String, episode: EpisodeRef, left: Int, minutes: Int, named: String? = null) =
    ContinueEntry(
        UUID(0, n.toLong()),
        title(n, name, MediaType.show),
        episode,
        left,
        minutes,
        isFinale = left == 1,
        nextName = named
    )

internal val severance = card(1, "Severance", EpisodeRef(2, 8), 3, 140, "Sweet Vitriol")
internal val finale = card(2, "The Last of Us", EpisodeRef(2, 7), 1, 50, "Convergence")

private val shows = listOf(
    severance,
    finale,
    card(3, "Frieren: Beyond Journey’s End", EpisodeRef(1, 14), 15, 350, "Privilege of the Young"),
    card(4, "Slow Horses", EpisodeRef(4, 3), 4, 180, "Penny for Your Thoughts"),
    card(5, "The Bear", EpisodeRef(3, 2), 9, 300, "Next"),
    card(6, "Andor", EpisodeRef(2, 4), 9, 420, "Ever Been to Ghorman?")
)

internal fun airing(
    n: Int,
    at: String,
    known: Boolean = true,
    watched: Boolean = false,
    kind: CalendarEntry.Kind = CalendarEntry.Kind.regular
) = CalendarEntry(
    UUID(0, n.toLong()),
    listOf("Severance", "The Last of Us", "Frieren: Beyond Journey’s End", "Slow Horses", "The Bear")[(n - 1) % 5]
        .let { title(n, it, MediaType.show, network = "HBO") },
    2,
    n,
    OffsetDateTime.parse(at),
    known,
    watched,
    kind,
    episodeName = "Sweet Vitriol"
)

internal val tonight = airing(8, "2026-10-21T20:00:00Z")

private val week = listOf(
    airing(1, "2026-10-19T00:00:00Z", known = false, watched = true),
    airing(2, "2026-10-20T20:00:00Z", kind = CalendarEntry.Kind.finale),
    tonight,
    airing(3, "2026-10-21T21:00:00Z", kind = CalendarEntry.Kind.premiere),
    airing(4, "2026-10-21T22:00:00Z"),
    airing(5, "2026-10-21T22:30:00Z"),
    airing(6, "2026-10-24T19:00:00Z")
)

internal val albums = listOf(
    "Blue Rev" to "Alvvays",
    "Promises" to "Floating Points, Pharoah Sanders & The London Symphony Orchestra",
    "In Rainbows" to "Radiohead",
    "Vespertine" to "Björk",
    "Blackstar" to "David Bowie"
).mapIndexed { at, (name, artist) ->
    LibraryEntry(
        UUID(2, at.toLong()),
        title(20 + at, name, MediaType.album, byline = artist),
        LibraryStatus.inProgress,
        false,
        now.toOffsetDateTime(),
        now.toOffsetDateTime(),
        false
    )
}

/** Five days, today not yet among them. */
internal val streak = StreakState(
    5,
    12,
    false,
    (15..21).map { StreakDayState(LocalDate.of(2026, 10, it), it in 16..20) }
)

internal val full = WidgetSnapshot(shows, week, albums, streak)
internal val empty = WidgetSnapshot(emptyList(), emptyList(), emptyList(), StreakState(0, 0, false, emptyList()))

/** The app around this module has the activity that a tap opens. */
internal fun Context.withLauncher(): Context = apply {
    val main = ComponentName(packageName, "app.aaru.MainActivity")
    val packages = shadowOf(packageManager)
    packages.addActivityIfNotPresent(main)
    packages.addIntentFilterForActivity(
        main,
        IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
    )
}
