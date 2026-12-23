package app.aaru.rules

import app.aaru.api.generated.models.BoardComment
import app.aaru.api.generated.models.SocialUser
import java.time.OffsetDateTime
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The cases of `BoardRulesTests` in aaru-core, with the same inputs. */
class BoardRulesTest {
    private fun id(name: String) = UUID.nameUUIDFromBytes(name.toByteArray())

    private fun comment(name: String, replyTo: String? = null, deleted: Boolean = false, by: String? = null) =
        BoardComment(
            id = id(name),
            postId = id("post"),
            body = name,
            mentions = emptyList(),
            mentionsAgent = false,
            deleted = deleted,
            createdAt = OffsetDateTime.parse("2026-10-22T12:00:00Z"),
            fromAgent = false,
            author = by?.let { SocialUser(id(it), it) },
            replyTo = replyTo?.let(::id),
            mine = true
        )

    private fun ids(vararg names: String) = names.map(::id)

    private val List<BoardComment>.ids get() = map { it.id }

    @Test
    fun `a rating shows out of ten`() {
        assertEquals("8.5/10", BoardRules.score(8.5))
        assertEquals("10/10", BoardRules.score(10.0))
        assertEquals("0/10", BoardRules.score(0.0))
        assertEquals("7.5", BoardRules.number(7.5))
    }

    @Test
    fun `older posts only after a full Recent page`() {
        assertTrue(BoardRules.hasOlder(sortIsRecent = true, pageCount = 20))
        assertFalse(BoardRules.hasOlder(sortIsRecent = true, pageCount = 19))
        assertFalse(BoardRules.hasOlder(sortIsRecent = false, pageCount = 20))
    }

    @Test
    fun `a review effect says what it does to the library`() {
        assertEquals(
            ReviewEffect.Adds(8.0, mayBeAiring = false),
            BoardRules.reviewEffect(isShow = false, inLibrary = false, rating = 8.0)
        )
        assertEquals(
            ReviewEffect.Adds(9.0, mayBeAiring = true),
            BoardRules.reviewEffect(isShow = true, inLibrary = false, rating = 9.0)
        )
        assertEquals(
            ReviewEffect.UpdatesRating(9.0),
            BoardRules.reviewEffect(isShow = false, inLibrary = true, rating = 9.0)
        )
        assertNull(BoardRules.reviewEffect(isShow = false, inLibrary = false, rating = null))
    }

    @Test
    fun `threads replies under their parent`() {
        val threads =
            BoardRules.threads(listOf(comment("C1"), comment("R1", "C1"), comment("C2"), comment("R2", "C1")))
        assertEquals(ids("C1", "C2"), threads.map { it.comment.id })
        assertEquals(listOf(ids("R1", "R2"), emptyList()), threads.map { it.replies.ids })
        val orphan = BoardRules.threads(listOf(comment("O", "gone"))).single()
        assertEquals(id("O"), orphan.comment.id)
        assertTrue(orphan.replies.isEmpty())
    }

    @Test
    fun `a reply to a reply lands under its root`() {
        val thread =
            BoardRules.threads(listOf(comment("C1"), comment("R1", "C1"), comment("R1a", "R1"))).single()
        assertEquals(ids("R1", "R1a"), thread.replies.ids)
    }

    @Test
    fun `replies stay under a deleted parent`() {
        val items = listOf(comment("C1", deleted = true), comment("R1", "C1"), comment("R2", "C1"))
        assertEquals(ids("R1", "R2"), BoardRules.threads(items).single().replies.ids)
    }

    @Test(timeout = 5_000)
    fun `a cycle makes top-level threads and does not hang`() {
        val threads = BoardRules.threads(listOf(comment("A", "B"), comment("B", "A")))
        assertEquals(ids("A", "B"), threads.map { it.comment.id })
        assertTrue(threads.all { it.replies.isEmpty() })
    }

    @Test
    fun `merge drops repeats and keeps first-seen order`() {
        val (a, b, c) = listOf("a", "b", "c").map { comment(it) }
        assertEquals(ids("a", "b", "c"), BoardRules.merge(listOf(a, b), listOf(b, c)).ids)
    }

    @Test
    fun `loads more whenever next is set`() {
        assertTrue(BoardRules.shouldLoadMore("x"))
        assertFalse(BoardRules.shouldLoadMore(null))
        assertFalse(BoardRules.shouldLoadMore(""))
    }

    @Test
    fun `toggles an upvote and never goes below zero`() {
        val on = BoardRules.toggleUpvote(Upvote(3, upvotedByMe = false))
        assertEquals(Upvote(4, upvotedByMe = true), on)
        assertEquals(Upvote(3, upvotedByMe = false), BoardRules.toggleUpvote(on))
        assertEquals(Upvote(0, upvotedByMe = false), BoardRules.toggleUpvote(Upvote(0, upvotedByMe = true)))
    }

    @Test
    fun `tells an empty Board from a quiet one`() {
        assertEquals(EmptyBoard.NoFriends, BoardRules.empty(postCount = 0, friendCount = 0))
        assertEquals(EmptyBoard.Quiet, BoardRules.empty(postCount = 0, friendCount = 2))
        assertNull(BoardRules.empty(postCount = 1, friendCount = 2))
    }

    @Test
    fun `names the first two upvoters, then counts the rest`() {
        assertNull(BoardRules.upvoters(emptyList()))
        assertEquals(Upvoters(listOf("Ana"), 0), BoardRules.upvoters(listOf("Ana")))
        assertEquals(Upvoters(listOf("Ana", "Ben"), 0), BoardRules.upvoters(listOf("Ana", "Ben")))
        assertEquals(Upvoters(listOf("Ana", "Ben"), 1), BoardRules.upvoters(listOf("Ana", "Ben", "Cy")))
        assertEquals(
            Upvoters(listOf("Ana", "Ben"), 10),
            BoardRules.upvoters(listOf("Ana", "Ben") + List(10) { "x" })
        )
    }

    @Test
    fun `a deleted comment with live replies becomes a blank row`() {
        val left = BoardRules.drop(listOf(comment("a", by = "ana"), comment("b", "a")), id("a"))
        assertEquals(ids("a", "b"), left.ids)
        val blank = left.first()
        assertTrue(blank.deleted)
        assertTrue(blank.body.isEmpty())
        assertNull(blank.author)
        assertNull(blank.mine)
        assertEquals(ids("b"), BoardRules.threads(left).first().replies.ids)
    }

    @Test
    fun `a deleted comment without replies leaves, and so does an emptied deleted parent`() {
        assertTrue(BoardRules.drop(listOf(comment("a")), id("a")).isEmpty())
        assertTrue(BoardRules.drop(listOf(comment("a", deleted = true), comment("b", "a")), id("b")).isEmpty())
        val kept = listOf(comment("a"), comment("b", "a"), comment("c", "a"))
        assertEquals(ids("a", "c"), BoardRules.drop(kept, id("b")).ids)
        assertEquals(ids("a", "b", "c"), BoardRules.drop(kept, id("zzz")).ids)
    }

    @Test
    fun `replies go under the top-level comment, tagging the author`() {
        assertEquals(ReplyTarget(id("a"), ""), BoardRules.replyTarget(comment("a", by = "ana")))
        assertEquals(ReplyTarget(id("a"), "@ben "), BoardRules.replyTarget(comment("b", "a", by = "ben")))
        // An orphan is shown at the top but still answered under its own replyTo.
        assertEquals(id("gone"), BoardRules.replyTarget(comment("b", "gone", by = "ben")).id)
    }

    @Test
    fun `swaps a prefill without losing typed words`() {
        assertEquals("@ben ", BoardRules.prefillReply("", from = "", to = "@ben "))
        assertEquals("@ben hi", BoardRules.prefillReply("hi", from = "", to = "@ben "))
        assertEquals("@cy ", BoardRules.prefillReply("@ben ", from = "@ben ", to = "@cy "))
        assertEquals("@cy great", BoardRules.prefillReply("@ben great", from = "@ben ", to = "@cy "))
        assertEquals("", BoardRules.prefillReply("@ben ", from = "@ben ", to = ""))
        assertEquals("hi", BoardRules.prefillReply("@ben hi", from = "@ben ", to = ""))
    }

    @Test
    fun `remaining shows only near the limit`() {
        assertNull(BoardRules.remaining("a".repeat(3799)))
        assertEquals(200, BoardRules.remaining("a".repeat(3800)))
        assertEquals(150, BoardRules.remaining("a".repeat(3850)))
        assertEquals(-10, BoardRules.remaining("a".repeat(4010)))
        assertNull(BoardRules.remaining("hi", limit = 1000))
    }
}
