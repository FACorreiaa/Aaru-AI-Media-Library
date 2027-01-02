package app.aaru.data.friends

import app.aaru.api.AaruClient
import app.aaru.api.generated.models.FriendRequest
import app.aaru.api.generated.models.SocialUser
import app.aaru.data.CallResult
import app.aaru.testing.ApiServerRule
import java.time.OffsetDateTime
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** The real client against a stand-in server, which answers by path: the page is read in parts at once. */
class FriendsKeeperTest {
    @get:Rule
    val server = ApiServerRule()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val friends by lazy {
        FriendsKeeper(AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { })), scope)
    }

    private val answers = ConcurrentHashMap<String, Pair<Int, String>>()
    private val asked = CopyOnWriteArrayList<String>()

    /** Holds back the answer to one request until the test lets it go. */
    private val held = ConcurrentHashMap<String, CountDownLatch>()

    private val ana = SocialUser(UUID(0, 1), "ana", displayName = "Ana")
    private val rui = SocialUser(UUID(0, 2), "rui")
    private val people get() = friends.state.value.people

    @Before
    fun answersByPath() {
        server.server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val what = "${request.method} ${request.target}"
                asked += what
                // The answer as it is now, however late it is let go.
                val (code, json) = answers[what.substringBefore("=")] ?: (404 to "")
                held[what]?.await(WAIT, TimeUnit.SECONDS)
                return MockResponse
                    .Builder()
                    .code(code)
                    .addHeader("Content-Type", "application/json")
                    .body(json)
                    .build()
            }
        }
        answers["GET /v1/me"] = 200 to """{"userId":"${UUID(0, 9)}","providers":[],"handle":"me"}"""
        list("friends", ana)
        list("blocks")
        requests(incoming = listOf(rui))
        answers["GET /v1/activity"] = 200 to activity(row("a", ana), row("b", rui), next = "2026-12-30T10:00:00Z")
    }

    private fun json(user: SocialUser): String {
        val name = user.displayName?.let { ""","displayName":"$it"""" }.orEmpty()
        return """{"userId":"${user.userId}","handle":"${user.handle}"$name}"""
    }

    private fun list(name: String, vararg users: SocialUser) {
        answers["GET /v1/social/$name"] = 200 to """{"items":[${users.joinToString { json(it) }}]}"""
    }

    private fun request(user: SocialUser) = """{"id":"${user.userId}","user":${json(user)},"createdAt":"$NOON"}"""

    private fun requests(incoming: List<SocialUser> = emptyList(), outgoing: List<SocialUser> = emptyList()) {
        val asking = incoming.joinToString { request(it) }
        val waiting = outgoing.joinToString { request(it) }
        answers["GET /v1/social/friend-requests"] = 200 to """{"incoming":[$asking],"outgoing":[$waiting]}"""
    }

    private fun row(id: String, user: SocialUser): String {
        val title = """{"id":"${UUID(0, 7)}","type":"movie","title":"Arrival","isAnime":false,"ids":{}}"""
        val did = """"day":"2027-01-01","episodes":0,"finished":true,"at":"$NOON""""
        return """{"id":"$id","user":${json(user)},"title":$title,$did}"""
    }

    private fun activity(vararg rows: String, next: String? = null) =
        """{"items":[${rows.joinToString()}]${next?.let { ""","nextBefore":"$it"""" }.orEmpty()}}"""

    private fun rows() = friends.state.value.lately.rows.map { it.id }

    private val fromRui = FriendRequest(rui.userId, rui, OffsetDateTime.parse(NOON))

    @Test
    fun `the page has the user's handle, friends, requests both ways, blocks and two weeks of theirs`(): Unit =
        runBlocking {
            requests(incoming = listOf(rui), outgoing = listOf(ana))
            list("blocks", rui)
            friends.refresh()
            val fromAna = FriendRequest(ana.userId, ana, OffsetDateTime.parse(NOON))
            assertEquals(People("me", listOf(ana), listOf(fromRui), listOf(fromAna), listOf(rui)), people)
            assertEquals(listOf("a", "b"), rows())
            assertFalse(friends.state.value.isLoading)
            assertNull(friends.state.value.problem)
        }

    @Test
    fun `a list that did not come is never shown as an empty one`(): Unit = runBlocking {
        answers["GET /v1/social/blocks"] = 500 to ""
        friends.refresh()
        assertNull(people)
        assertEquals(FriendsProblem(act = null, CallResult.Refused(null)), friends.state.value.problem)
        list("blocks")
        friends.refresh()
        assertEquals(listOf(ana), people?.friends)
        assertNull(friends.state.value.problem)
        answers["GET /v1/social/friends"] = 500 to ""
        friends.refresh()
        assertEquals("what was there stays", listOf(ana), people?.friends)
    }

    @Test
    fun `earlier activity goes under what is there, and a row in both pages is shown once`(): Unit = runBlocking {
        friends.refresh()
        answers["GET /v1/activity?before"] = 200 to activity(row("b", rui), row("c", ana))
        assertTrue(friends.act(FriendAct.Earlier))
        assertEquals(listOf("a", "b", "c"), rows())
        assertEquals("GET /v1/activity?before=2026-12-30T10%3A00%3A00Z", asked.last())
        assertNull(friends.state.value.lately.next)
    }

    @Test
    fun `nothing of somebody blocked is left, also when the page cannot be read again`(): Unit = runBlocking {
        requests(incoming = listOf(rui), outgoing = listOf(ana))
        friends.refresh()
        answers["PUT /v1/social/blocks/${ana.userId}"] = 204 to ""
        answers["GET /v1/social/friends"] = 500 to ""
        answers["GET /v1/activity"] = 500 to ""
        assertTrue(friends.act(FriendAct.Block(ana)))
        assertEquals(emptyList<SocialUser>(), people?.friends)
        assertEquals(emptyList<FriendRequest>(), people?.outgoing)
        assertEquals(listOf(fromRui), people?.incoming)
        assertEquals(listOf("b"), rows())
    }

    @Test
    fun `a page on its way while somebody is blocked does not bring them back`(): Unit = runBlocking {
        friends.refresh()
        val late = CountDownLatch(1)
        held["GET /v1/social/friends"] = late
        asked.clear()
        val reading = async(Dispatchers.Default) { friends.refresh() }
        while ("GET /v1/social/friends" !in asked) delay(POLL)
        answers["PUT /v1/social/blocks/${ana.userId}"] = 204 to ""
        // Read again after the block, it does not come: what is there is what the block left.
        answers["GET /v1/social/friends"] = 500 to ""
        val blocking = async(Dispatchers.Default) { friends.act(FriendAct.Block(ana)) }
        friends.state.first { it.working != null }
        late.countDown()
        reading.await()
        assertTrue(blocking.await())
        assertEquals(emptyList<SocialUser>(), people?.friends)
    }

    @Test
    fun `asking says what came of it, and a refusal is the server's own words`(): Unit = runBlocking {
        answers["POST /v1/social/friend-requests"] = 200 to """{"user":${json(rui)},"relationship":"outgoing"}"""
        assertTrue(friends.act(FriendAct.Ask(" @Rui ")))
        assertEquals(FriendsNews.Asked(rui), friends.state.value.news)
        answers["POST /v1/social/friend-requests"] = 200 to """{"user":${json(rui)},"relationship":"friend"}"""
        friends.act(FriendAct.Ask("rui"))
        assertEquals("they had asked first", FriendsNews.Friends(rui), friends.state.value.news)
        answers["POST /v1/social/friend-requests"] =
            404 to """{"code":"not_found","message":"No one has that handle."}"""
        val act = FriendAct.Ask("nobody")
        assertFalse(friends.act(act))
        val problem = FriendsProblem(act, CallResult.Refused("No one has that handle."))
        assertEquals(problem, friends.state.value.problem)
        assertNull(friends.state.value.news)
    }

    @Test
    fun `accepting makes a friend, and declining or cancelling takes the request away`(): Unit = runBlocking {
        friends.refresh()
        answers["POST /v1/social/friend-requests/${rui.userId}/accept"] = 200 to json(rui)
        requests()
        list("friends", ana, rui)
        assertTrue(friends.act(FriendAct.Accept(fromRui)))
        assertEquals(FriendsNews.Friends(rui), friends.state.value.news)
        assertEquals(People("me", listOf(ana, rui)), people)

        requests(incoming = listOf(rui))
        friends.refresh()
        answers["DELETE /v1/social/friend-requests/${rui.userId}"] = 204 to ""
        requests()
        assertTrue(friends.act(FriendAct.Withdraw(fromRui)))
        assertEquals(emptyList<FriendRequest>(), people?.incoming)
    }

    @Test
    fun `a friend is removed, a block is lifted and a handle is chosen`(): Unit = runBlocking {
        list("blocks", rui)
        friends.refresh()
        answers["DELETE /v1/social/friends/${ana.userId}"] = 204 to ""
        answers["DELETE /v1/social/blocks/${rui.userId}"] = 204 to ""
        answers["PUT /v1/me/profile"] = 200 to """{"userId":"${UUID(0, 9)}","providers":[],"handle":"new_me"}"""
        // From here only what the taps themselves change is seen.
        answers["GET /v1/me"] = 500 to ""
        assertTrue(friends.act(FriendAct.Remove(ana)))
        assertTrue(friends.act(FriendAct.Unblock(rui)))
        assertTrue(friends.act(FriendAct.ChooseHandle("@New_Me")))
        assertEquals(People("new_me", incoming = listOf(fromRui)), people)
    }

    @Test
    fun `one act at a time, and nothing from before a sign-out shows after it`(): Unit = runBlocking {
        friends.refresh()
        val block = "PUT /v1/social/blocks/${ana.userId}"
        answers[block] = 204 to ""
        val late = CountDownLatch(1)
        held[block] = late
        val blocking = async(Dispatchers.Default) { friends.act(FriendAct.Block(ana)) }
        friends.state.first { it.working != null }
        assertFalse(friends.act(FriendAct.Remove(ana)))
        friends.reset()
        late.countDown()
        blocking.await()
        assertEquals(FriendsState(), friends.state.value)
    }

    private companion object {
        const val NOON = "2027-01-01T12:00:00Z"
        const val WAIT = 10L
        const val POLL = 5L
    }
}
