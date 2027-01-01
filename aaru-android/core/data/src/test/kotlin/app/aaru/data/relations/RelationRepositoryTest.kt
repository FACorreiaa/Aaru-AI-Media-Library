package app.aaru.data.relations

import app.aaru.api.AaruClient
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.Relation
import app.aaru.api.generated.models.RelationOrder
import app.aaru.api.generated.models.TreeBranchKind
import app.aaru.data.CallResult
import app.aaru.testing.ApiServerRule
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The real client against a stand-in server. */
class RelationRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    private val relations by lazy {
        RelationRepository(AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { })))
    }

    private fun asked() = checkNotNull(server.server.takeRequest(5, TimeUnit.SECONDS)).let {
        "${it.method} ${it.target}"
    }

    private fun <T> done(answer: CallResult<T>): T = (answer as CallResult.Done).value

    @Test
    fun `a title's graph comes in release order, or in the story's when asked, without what has no page here`() {
        repeat(2) { server.answer(200, GRAPH) }
        val graph = done(runBlocking { relations.title(ID) })
        assertEquals(listOf("a", "b"), graph.nodes.map { it.key })
        assertEquals(listOf(Relation.sequel), graph.edges.map { it.relation })
        runBlocking { relations.title(ID, RelationOrder.story) }
        assertEquals("GET /v1/titles/$ID/relations", asked())
        assertEquals("GET /v1/titles/$ID/relations?order=story", asked())
    }

    @Test
    fun `a title's tree comes with the cast, without what has no page here`() {
        server.answer(200, TREE)
        val tree = done(runBlocking { relations.tree(ID) })
        assertEquals(listOf(TreeBranchKind.leadActor), tree.branches.map { it.kind })
        assertEquals("GET /v1/titles/$ID/tree?cast=true", asked())
    }

    @Test
    fun `a list's graph has the same shape`() {
        server.answer(200, GRAPH)
        assertEquals("a", done(runBlocking { relations.list(ID) }).startHere)
        assertEquals("GET /v1/lists/$ID/graph", asked())
    }

    @Test
    fun `a title is found by its provider's id`() {
        server.answer(200, """{"title":{"id":"$ID","type":"movie","title":"Dune","isAnime":false,"ids":{}}}""")
        val ref = MediaRef(MediaType.movie, ids = ExternalIds(tmdb = "438631"), title = "Dune")
        assertEquals(ID, done(runBlocking { relations.find(ref) }))
        val request = checkNotNull(server.server.takeRequest(5, TimeUnit.SECONDS))
        assertEquals("/v1/titles/resolve", request.target)
        assertEquals("""{"type":"movie","ids":{"tmdb":"438631"},"title":"Dune"}""", request.body?.utf8())
    }

    @Test
    fun `the chain becomes an import to review, and a refusal keeps the server's words`() {
        server.answer(202, JOB)
        assertEquals(ID, done(runBlocking { relations.planChain(ID, RelationOrder.story) }))
        assertEquals("POST /v1/titles/$ID/relations/chain?order=story", asked())
        server.answer(429, """{"code":"capture_limit","message":"That is all for today."}""")
        assertEquals(
            CallResult.Refused("That is all for today."),
            runBlocking { relations.planChain(ID, RelationOrder.release) }
        )
        assertEquals("POST /v1/titles/$ID/relations/chain", asked())
    }

    private companion object {
        val ID = UUID(0, 9)
        const val GRAPH = """{"order":"release","storyOrderAvailable":true,"partial":false,"startHere":"a","nodes":[
            {"key":"a","ref":{"type":"movie"},"rank":0,"lane":0,"mainChain":true,"centre":true},
            {"key":"b","ref":{"type":"movie"},"rank":1,"lane":0,"mainChain":true,"centre":false},
            {"key":"c","ref":{"type":"podcast"},"rank":1,"lane":1,"mainChain":false,"centre":false}],
            "edges":[{"from":"a","to":"b","relation":"sequel"},{"from":"b","to":"c","relation":"adaptation"}]}"""
        const val TREE = """{"partial":false,"root":{"key":"r","ref":{"type":"movie"},"pick":"root"},"branches":[
            {"kind":"lead_actor","label":"Amy Adams","nodes":[{"key":"a","ref":{"type":"movie"},"pick":"next"}]},
            {"kind":"series","nodes":[{"key":"b","ref":{"type":"podcast"},"pick":"series"}]},
            {"kind":"composer","nodes":[{"key":"c","ref":{"type":"movie"},"pick":"next"}]}]}"""
        val JOB = """{"id":"$ID","source":"capture","state":"queued","rowsTotal":0,"rowsMatched":0,
            "stats":{"created":0,"updated":0,"skipped":0,"unmatched":0},
            "createdAt":"2027-01-01T12:00:00Z","updatedAt":"2027-01-01T12:00:00Z"}"""
    }
}
