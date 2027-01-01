package app.aaru.rules

import app.aaru.api.generated.models.ChatRoadmap
import app.aaru.api.generated.models.ChatRoadmapItem

// The list Aaru planned in a chat (ASK-011; iOS: `RoadmapCardView`), as it named the titles, before any is matched.

public val ChatRoadmap.titles: Int get() = steps.sumOf { it.items.size }

/** How many steps have a name. None is a plain list. */
public val ChatRoadmap.stages: Int get() = steps.count { it.heading != null }

/** Null for a kind added after this app was built. */
public val ChatRoadmapItem.kind: MediaKind?
    get() = when (type) {
        ChatRoadmapItem.Type.movie -> MediaKind.Film
        ChatRoadmapItem.Type.show -> MediaKind.Show
        ChatRoadmapItem.Type.book -> MediaKind.Book
        ChatRoadmapItem.Type.manga -> MediaKind.Manga
        else -> null
    }

/** Whether the title at [index] is the first of two read side by side: the next one shares its number. */
public fun List<ChatRoadmapItem>.startsPair(index: Int): Boolean {
    val pair = getOrNull(index)?.pair ?: return false
    return getOrNull(index - 1)?.pair != pair && getOrNull(index + 1)?.pair == pair
}
