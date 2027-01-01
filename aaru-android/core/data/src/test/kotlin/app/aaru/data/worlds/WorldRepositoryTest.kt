package app.aaru.data.worlds

import app.aaru.api.AaruClient
import app.aaru.api.generated.models.WorldLaneKind
import app.aaru.api.generated.models.WorldState
import app.aaru.data.CallResult
import app.aaru.testing.ApiServerRule
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The real client against a stand-in server. */
class WorldRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    private val worlds by lazy {
        WorldRepository(AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { })))
    }

    private fun asked() = checkNotNull(server.server.takeRequest(5, TimeUnit.SECONDS)).let {
        "${it.method} ${it.target}"
    }

    private fun <T> done(answer: CallResult<T>): T = (answer as CallResult.Done).value

    @Test
    fun `a title's World comes with its lanes, without one this app does not know`() {
        server.answer(200, WORLD)
        val world = done(runBlocking { worlds.of(ID) })
        assertEquals(listOf(WorldLaneKind.book, WorldLaneKind.film), world.lanes.map { it.kind })
        assertEquals(listOf("b" to "f"), world.links.map { it.from to it.to })
        assertEquals("GET /v1/titles/$ID/world", asked())
    }

    @Test
    fun `a World that is still being built says so`() {
        server.answer(200, BUILDING)
        assertEquals(WorldState.building, done(runBlocking { worlds.of(ID) }).state)
    }

    @Test
    fun `the user's Worlds keep the server's order`() {
        server.answer(
            200,
            """{"worlds":[
                {"id":"$ID","name":"Dune","total":5,"finished":2,"kinds":["book","game"],"titleId":"$ID"},
                {"id":"$ID","name":"Alien","total":2,"finished":2,"kinds":["film"],"titleId":"$ID"}]}"""
        )
        val mine = done(runBlocking { worlds.mine() })
        assertEquals(listOf("Dune", "Alien"), mine.map { it.name })
        assertEquals(listOf(WorldLaneKind.book), mine.first().kinds)
        assertEquals("GET /v1/me/worlds", asked())
    }

    @Test
    fun `the rest becomes an import to review, and a refusal keeps the server's words`() {
        server.answer(202, JOB)
        assertEquals(ID, done(runBlocking { worlds.planRest(ID) }))
        assertEquals("POST /v1/titles/$ID/world/plan", asked())
        server.answer(422, """{"code":"nothing_to_add","message":"You have all of it."}""")
        assertEquals(CallResult.Refused("You have all of it."), runBlocking { worlds.planRest(ID) })
    }

    private companion object {
        val ID = UUID(0, 9)
        const val WORLD = """{"state":"ready","name":"Dune","total":3,"finished":1,"truncated":false,"partial":false,
            "kinds":["book","film","game"],"lanes":[
            {"kind":"book","titles":[{"key":"b","ref":{"type":"book"},"side":false,"next":false}]},
            {"kind":"film","titles":[{"key":"f","ref":{"type":"movie"},"side":false,"next":true}]},
            {"kind":"game","titles":[{"key":"g","ref":{"type":"game"},"side":true,"next":false}]}],
            "links":[{"from":"b","to":"f","relation":"adaptation"},{"from":"b","to":"g","relation":"adaptation"}]}"""
        const val BUILDING = """{"state":"building","total":0,"finished":0,"truncated":false,"partial":false,
            "kinds":[],"lanes":[],"links":[]}"""
        val JOB = """{"id":"$ID","source":"capture","state":"queued","rowsTotal":0,"rowsMatched":0,
            "stats":{"created":0,"updated":0,"skipped":0,"unmatched":0},
            "createdAt":"2027-01-01T12:00:00Z","updatedAt":"2027-01-01T12:00:00Z"}"""
    }
}
