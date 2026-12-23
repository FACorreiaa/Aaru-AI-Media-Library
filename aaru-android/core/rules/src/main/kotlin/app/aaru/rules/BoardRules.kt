package app.aaru.rules

import app.aaru.api.generated.models.BoardComment
import java.util.UUID

/** One top-level comment and the replies hung from it. Threads are one level deep. */
public data class BoardThread(val comment: BoardComment, val replies: List<BoardComment>)

/** What posting a review does to the library. The words are the app's. */
public sealed interface ReviewEffect {
    public val rating: Double

    /** Already in the library: the rating changes and the status stays. */
    public data class UpdatesRating(override val rating: Double) : ReviewEffect

    /** Added as finished, or as in progress for a show that is still airing. */
    public data class Adds(override val rating: Double, val mayBeAiring: Boolean) : ReviewEffect
}

/** Who upvoted: the first one or two names, and how many more there are. */
public data class Upvoters(val names: List<String>, val others: Int)

/** Where a reply goes, and what its box starts with. */
public data class ReplyTarget(val id: UUID, val prefill: String)

public data class Upvote(val upvotes: Int, val upvotedByMe: Boolean)

public enum class EmptyBoard { NoFriends, Quiet }

/**
 * How the friends-only Board reads (BOARD-003): `BoardRules` in aaru-core and
 * `aaru-client/src/lib/board/model.ts`. The three must not diverge in meaning. Display rules only;
 * every rule about who sees what is the server's.
 */
@Suppress("TooManyFunctions") // One small function per rule, as in the Swift original.
public object BoardRules {
    /** Posts per Recent page: the server's default page size. */
    public const val PAGE_SIZE: Int = 20

    private const val MAX_LENGTH = 4000
    private const val COUNT_FROM = 200
    private const val NAMED = 2

    /** Whether "Show older" is offered: a full Recent page may have more behind it; Top never pages. */
    public fun hasOlder(sortIsRecent: Boolean, pageCount: Int): Boolean = sortIsRecent && pageCount >= PAGE_SIZE

    /** "8", or "8.5" for a half point: a rating's number wherever it shows (LIB-009). */
    public fun number(rating: Double): String = if (rating % 1 == 0.0) rating.toInt().toString() else rating.toString()

    /** A rating as it shows everywhere: "8.5/10". 0 is a score like any other. */
    public fun score(rating: Double): String = "${number(rating)}/10"

    /** Null without a rating: the review changes nothing in the library. */
    public fun reviewEffect(isShow: Boolean, inLibrary: Boolean, rating: Double?): ReviewEffect? = when {
        rating == null -> null
        inLibrary -> ReviewEffect.UpdatesRating(rating)
        else -> ReviewEffect.Adds(rating, mayBeAiring = isShow)
    }

    /**
     * Replies under their top-level comment. A reply to a reply goes to its root; a missing parent
     * makes a reply top-level; a cycle makes its members top-level rather than hang.
     */
    public fun threads(items: List<BoardComment>): List<BoardThread> {
        val byId = items.asReversed().associateBy { it.id }
        val roots = items.map { it to rootOf(it, byId) }
        val replies = roots.filter { it.second != null }.groupBy({ it.second }, { it.first })
        return roots
            .filter { it.second == null }
            .map { (comment, _) -> BoardThread(comment, replies[comment.id].orEmpty()) }
    }

    /** The top-level comment [comment] hangs from; null when it is top-level itself. */
    private fun rootOf(comment: BoardComment, byId: Map<UUID, BoardComment>): UUID? {
        val seen = mutableSetOf(comment.id)
        var current = comment
        while (true) {
            val parent = current.replyTo?.let(byId::get) ?: break
            if (!seen.add(parent.id)) return null
            current = parent
        }
        return current.id.takeIf { it != comment.id }
    }

    /** Comment pages joined by id, first-seen order kept. */
    public fun merge(current: List<BoardComment>, page: List<BoardComment>): List<BoardComment> =
        (current + page).distinctBy { it.id }

    /** A page can be empty and still have a next one (a cursor skipping hidden rows). */
    public fun shouldLoadMore(next: String?): Boolean = !next.isNullOrEmpty()

    public fun toggleUpvote(upvote: Upvote): Upvote = if (upvote.upvotedByMe) {
        Upvote(maxOf(0, upvote.upvotes - 1), upvotedByMe = false)
    } else {
        Upvote(upvote.upvotes + 1, upvotedByMe = true)
    }

    /** Why an empty Board is empty: no friends yet, or friends who have not posted. Null with posts. */
    public fun empty(postCount: Int, friendCount: Int): EmptyBoard? = when {
        postCount > 0 -> null
        friendCount == 0 -> EmptyBoard.NoFriends
        else -> EmptyBoard.Quiet
    }

    /**
     * "Ana", "Ana and Ben", "Ana, Ben and 10 others", in parts. [names] are in the order given (the
     * caller puts "You" first when the viewer upvoted). Null with nobody.
     */
    public fun upvoters(names: List<String>): Upvoters? =
        if (names.isEmpty()) null else Upvoters(names.take(NAMED), maxOf(0, names.size - NAMED))

    /**
     * The loaded comments after one is deleted, as the server would page them: a top-level comment
     * with live replies stays as a blank "Comment deleted" row so its replies keep their place;
     * anything else leaves. A parent left with no live replies goes with it.
     */
    public fun drop(items: List<BoardComment>, id: UUID): List<BoardComment> {
        val target = items.firstOrNull { it.id == id } ?: return items
        fun hasLiveReplies(parent: UUID) = items.any { it.replyTo == parent && it.id != id && !it.deleted }
        return items.mapNotNull { comment ->
            when {
                comment.id == id -> tombstone(comment).takeIf { hasLiveReplies(id) }

                // The reply was the last live one under a deleted parent: the parent goes too.
                comment.id == target.replyTo && comment.deleted && !hasLiveReplies(comment.id) -> null

                else -> comment
            }
        }
    }

    private fun tombstone(comment: BoardComment) =
        comment.copy(deleted = true, body = "", author = null, mine = null, mentions = emptyList())

    /**
     * Reply on [comment]. A top-level comment is answered as itself. A reply is answered under its
     * top-level comment (its `replyTo`, loaded or not), tagging the reply's author.
     */
    public fun replyTarget(comment: BoardComment): ReplyTarget {
        val parent = comment.replyTo ?: return ReplyTarget(comment.id, "")
        return ReplyTarget(parent, comment.author?.let { "@${it.handle} " }.orEmpty())
    }

    /**
     * The box's text when the reply target changes from one prefill to another: an untouched box (or
     * one holding only the old prefill) takes the new one; typed words keep, with the new tag in
     * front unless they already start with it.
     */
    public fun prefillReply(text: String, from: String, to: String): String {
        if (text.isBlank() || text == from) return to
        val rest = text.removePrefix(from)
        return if (rest.startsWith(to)) rest else to + rest
    }

    /** How many characters are left, shown only near the limit: null until 200 or fewer remain. */
    public fun remaining(text: String, limit: Int = MAX_LENGTH): Int? =
        (limit - text.length).takeIf { it <= COUNT_FROM }
}
