package app.overtime.server

import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import io.ktor.websocket.readText
import kotlinx.serialization.json.*
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.*

private val MIN = 60_000L

/** One in-memory app per test, scripted cards, controllable clock. */
private class Env(seed: Int = 100) {
    val clock = AtomicLong(1_800_000_000_000L)
    val deck = ArrayDeque<Card>()
    val app = App(
        Config(true, 0, Config.DEV_SECRET, "jdbc:h2:mem:t${UUID.randomUUID()}${Config.H2_OPTS};DB_CLOSE_DELAY=-1", null, null, seed, "http://x"),
        Engine { deck.removeFirst() },
        clock::get,
    )
    fun deal(vararg r: String) = deck.addAll(cards(*r))
}

private fun env(seed: Int = 100, block: suspend ApplicationTestBuilder.(Env) -> Unit) = testApplication {
    val e = Env(seed)
    application { module(e.app) }
    block(e)
}

private fun String.j() = Json.parseToJsonElement(this).jsonObject
private fun JsonObject.s(k: String) = getValue(k).jsonPrimitive.content
private fun JsonObject.i(k: String) = getValue(k).jsonPrimitive.int

private suspend fun ApplicationTestBuilder.call(m: HttpMethod, path: String, token: String? = null, body: String? = null) =
    client.request(path) {
        method = m
        token?.let { header(HttpHeaders.Authorization, "Bearer $it") }
        body?.let { contentType(ContentType.Application.Json); setBody(it) }
    }

private suspend fun ApplicationTestBuilder.login(email: String, name: String, tz: Int = 0): String {
    val code = call(HttpMethod.Post, "/v1/auth/start", body = """{"email":"$email"}""").bodyAsText().j().s("devCode")
    val r = call(HttpMethod.Post, "/v1/auth/verify", body = """{"email":"$email","code":"$code","displayName":"$name","tzOffsetMinutes":$tz}""")
    assertEquals(HttpStatusCode.OK, r.status)
    return r.bodyAsText().j().s("token")
}

private suspend fun ApplicationTestBuilder.hand(t: String, stake: Int = 10, remaining: Int = 60, app: String = "app.x") =
    call(HttpMethod.Post, "/v1/hands", t, """{"appId":"$app","remainingMinutes":$remaining,"stakeMinutes":$stake}""")

private suspend fun ApplicationTestBuilder.pool(t: String, app: String = "app.x") =
    call(HttpMethod.Get, "/v1/pool?appId=$app", t).bodyAsText().j().getValue("inApp").jsonObject.i("pool")

private suspend fun ApplicationTestBuilder.err(r: HttpResponse, status: HttpStatusCode, code: String) {
    assertEquals(status, r.status)
    assertEquals(code, r.bodyAsText().j().s("error"))
}

class ApiTest {
    @Test fun health() = env {
        val r = call(HttpMethod.Get, "/health")
        assertEquals("""{"ok":true}""", r.bodyAsText())
    }

    @Test fun authFlow() = env {
        err(call(HttpMethod.Get, "/v1/me"), HttpStatusCode.Unauthorized, "unauthorized")
        val code = call(HttpMethod.Post, "/v1/auth/start", body = """{"email":"A@x.com"}""").bodyAsText().j().s("devCode")
        val wrong = if (code == "000000") "111111" else "000000"
        fun verify(c: String, name: String, email: String = "a@x.com") =
            """{"email":"$email","code":"$c","displayName":"$name","tzOffsetMinutes":330}"""
        err(call(HttpMethod.Post, "/v1/auth/verify", body = verify(wrong, "Zed")), HttpStatusCode.Unauthorized, "bad_code")
        val ok = call(HttpMethod.Post, "/v1/auth/verify", body = verify(code, "Zed"))
        assertEquals(HttpStatusCode.OK, ok.status)
        val me = call(HttpMethod.Get, "/v1/me", ok.bodyAsText().j().s("token")).bodyAsText().j()
        assertEquals("Zed", me.s("displayName"))
        assertEquals(3, me.i("handCap"))
        assertEquals(JsonNull, me.getValue("pausedUntil"))
        // code is single-use
        err(call(HttpMethod.Post, "/v1/auth/verify", body = verify(code, "Zed")), HttpStatusCode.Unauthorized, "bad_code")
        // name uniqueness is case-insensitive
        val c2 = call(HttpMethod.Post, "/v1/auth/start", body = """{"email":"b@x.com"}""").bodyAsText().j().s("devCode")
        err(call(HttpMethod.Post, "/v1/auth/verify", body = verify(c2, "zED", "b@x.com")), HttpStatusCode.Conflict, "name_taken")
        err(call(HttpMethod.Post, "/v1/auth/verify", body = verify(c2, "Z", "b@x.com")), HttpStatusCode.UnprocessableEntity, "bad_name")
    }

    @Test fun fiveAttemptsThenLocked() = env {
        val code = call(HttpMethod.Post, "/v1/auth/start", body = """{"email":"a@x.com"}""").bodyAsText().j().s("devCode")
        val wrong = if (code == "000000") "111111" else "000000"
        repeat(5) { call(HttpMethod.Post, "/v1/auth/verify", body = """{"email":"a@x.com","code":"$wrong","displayName":"Zed","tzOffsetMinutes":0}""") }
        err(call(HttpMethod.Post, "/v1/auth/verify", body = """{"email":"a@x.com","code":"$code","displayName":"Zed","tzOffsetMinutes":0}"""), HttpStatusCode.Unauthorized, "bad_code")
    }

    @Test fun malformedBodyIsClean400() = env {
        val r = call(HttpMethod.Post, "/v1/auth/start", body = "{nope")
        err(r, HttpStatusCode.BadRequest, "bad_request")
    }

    @Test fun fullHandMovesPool() = env { e ->
        val t = login("a@x.com", "Zed")
        assertEquals(100, pool(t))
        // player 10+6=16, dealer shows 9 (hidden 8 = 17); hit a 5 -> 21; stand -> win
        e.deal("10", "6", "9", "8", "5")
        val h = hand(t).bodyAsText().j()
        assertEquals("player_turn", h.s("state"))
        assertEquals("""{"r":"?","s":""}""", h.getValue("dealer").jsonArray[1].toString())
        assertEquals(JsonNull, h.getValue("dealerTotal"))
        assertEquals(1, h.i("handsToday"))
        val id = h.s("id")
        val hit = call(HttpMethod.Post, "/v1/hands/$id/hit", t).bodyAsText().j()
        assertEquals(21, hit.i("playerTotal"))
        val done = call(HttpMethod.Post, "/v1/hands/$id/stand", t).bodyAsText().j()
        assertEquals("settled", done.s("state"))
        assertEquals("win", done.s("outcome"))
        assertEquals(10, done.i("delta"))
        assertEquals(17, done.i("dealerTotal"))
        assertEquals(90, pool(t)) // won hand removes the stake
        assertEquals(HttpStatusCode.NotFound, call(HttpMethod.Get, "/v1/hands/open", t).status)

        e.deal("10", "6", "10", "8") // stand on 16 vs 18 -> lose, pool +10
        val id2 = hand(t, 20).bodyAsText().j().s("id")
        assertEquals("lose", call(HttpMethod.Post, "/v1/hands/$id2/stand", t).bodyAsText().j().s("outcome"))
        assertEquals(110, pool(t))
        // settled hands are returned as-is, never replayed
        assertEquals("lose", call(HttpMethod.Post, "/v1/hands/$id2/stand", t).bodyAsText().j().s("outcome"))
        assertEquals(110, pool(t))
    }

    @Test fun handRuleErrors() = env(seed = 25) { e ->
        val t = login("a@x.com", "Zed")
        err(hand(t, 0), HttpStatusCode.UnprocessableEntity, "bad_stake")
        err(hand(t, 61, 60), HttpStatusCode.UnprocessableEntity, "bad_stake")
        err(hand(t, 30, 60), HttpStatusCode.Conflict, "pool_low") // pool is 25

        e.deal("10", "6", "10", "8")
        val open = hand(t, 5)
        assertEquals(HttpStatusCode.OK, open.status)
        err(hand(t, 5), HttpStatusCode.Conflict, "hand_open")
        assertEquals(open.bodyAsText().j().s("id"), call(HttpMethod.Get, "/v1/hands/open", t).bodyAsText().j().s("id"))
        call(HttpMethod.Post, "/v1/hands/${open.bodyAsText().j().s("id")}/stand", t)

        // cap: lowering applies now, raising only from the next day
        val lowered = call(HttpMethod.Patch, "/v1/me", t, """{"handCap":1}""").bodyAsText().j()
        assertEquals(1, lowered.i("handCap"))
        err(hand(t, 5), HttpStatusCode.Forbidden, "hand_cap")
        assertEquals(1, call(HttpMethod.Patch, "/v1/me", t, """{"handCap":5}""").bodyAsText().j().i("handCap"))
        err(hand(t, 5), HttpStatusCode.Forbidden, "hand_cap")
        e.clock.addAndGet(24 * 60 * MIN) // next 06:00-day: raised cap kicks in
        e.deal("10", "6", "10", "8")
        assertEquals(HttpStatusCode.OK, hand(t, 5).status)

        // pause: cannot be shortened, longer replaces shorter
        val p30 = call(HttpMethod.Post, "/v1/me/pause", t, """{"duration":"30d"}""").bodyAsText().j().getValue("pausedUntil").jsonPrimitive.long
        val p24 = call(HttpMethod.Post, "/v1/me/pause", t, """{"duration":"24h"}""").bodyAsText().j().getValue("pausedUntil").jsonPrimitive.long
        assertEquals(p30, p24)
        err(call(HttpMethod.Post, "/v1/me/pause", t, """{"duration":"1h"}"""), HttpStatusCode.UnprocessableEntity, "bad_request")
        err(hand(t, 5), HttpStatusCode.Forbidden, "paused")
    }

    @Test fun tzEditCannotResetTodaysHands() = env { e ->
        val t = login("a@x.com", "Zed") // clock is 08:00 UTC, user tz 0
        e.deal("9", "7", "K", "5")
        assertEquals(HttpStatusCode.OK, hand(t, 5).status)
        e.clock.addAndGet(60 * MIN) // 09:00 UTC; UTC-3 makes it 06:00 local, a fresh day that would zero the count
        err(call(HttpMethod.Patch, "/v1/me", t, """{"tzOffsetMinutes":-180}"""), HttpStatusCode.Conflict, "tz_locked")
        assertEquals(HttpStatusCode.OK, call(HttpMethod.Patch, "/v1/me", t, """{"tzOffsetMinutes":60}""").status)
    }

    @Test fun pausedBlocksHands() = env { e ->
        val t = login("a@x.com", "Zed")
        call(HttpMethod.Post, "/v1/me/pause", t, """{"duration":"24h"}""")
        err(hand(t, 5), HttpStatusCode.Forbidden, "paused")
    }

    @Test fun abandonedHandSettlesAsLoss() = env { e ->
        val t = login("a@x.com", "Zed")
        e.deal("10", "6", "10", "8")
        hand(t, 10)
        e.clock.addAndGet(16 * MIN)
        assertEquals(HttpStatusCode.NotFound, call(HttpMethod.Get, "/v1/hands/open", t).status)
        assertEquals(110, pool(t))
    }

    @Test fun poolLiveBroadcastsAfterSettlement() = env { e ->
        val t = login("a@x.com", "Zed")
        val ws = createClient { install(io.ktor.client.plugins.websocket.WebSockets) }
        assertTrue(runCatching { ws.webSocket("/v1/pool/live?token=bad") {} }.isFailure) // handshake rejected
        ws.webSocket("/v1/pool/live?token=$t&appId=app.x") {
            assertEquals(100, (incoming.receive() as io.ktor.websocket.Frame.Text).readText().j().getValue("inApp").jsonObject.i("pool"))
            e.deal("10", "6", "10", "8")
            val id = hand(t, 10).bodyAsText().j().s("id")
            call(HttpMethod.Post, "/v1/hands/$id/stand", t) // lose -> pool 110
            assertEquals(110, (incoming.receive() as io.ktor.websocket.Frame.Text).readText().j().getValue("inApp").jsonObject.i("pool"))
        }
    }

    /** Settles a 10-min win (player 21 vs dealer 17) in [app]. */
    private suspend fun ApplicationTestBuilder.win(e: Env, t: String, app: String) {
        e.deal("10", "A", "9", "8")
        assertEquals("win", hand(t, 10, app = app).bodyAsText().j().s("outcome")) // natural auto-stands
    }

    @Test fun poolsAreIndependentPerApp() = env { e ->
        val t = login("a@x.com", "Zed")
        win(e, t, "app.a")
        assertEquals(90, pool(t, "app.a"))
        assertEquals(100, pool(t, "app.b")) // untouched pool = seed
        val feed = call(HttpMethod.Get, "/v1/pool?appId=app.b", t).bodyAsText().j().getValue("feed").jsonArray
        assertTrue(feed.isEmpty())
        assertEquals(1, call(HttpMethod.Get, "/v1/pool?appId=app.a", t).bodyAsText().j().getValue("feed").jsonArray.size)
        // aggregate fallback: seed once per pool with rows
        assertEquals(90, call(HttpMethod.Get, "/v1/pool", t).bodyAsText().j().getValue("inApp").jsonObject.i("pool"))
        assertEquals(HttpStatusCode.UnprocessableEntity, call(HttpMethod.Get, "/v1/pool?appId=", t).status)
    }

    @Test fun poolLowOnlyForExhaustedAppPool() = env(seed = 12) { e ->
        val t = login("a@x.com", "Zed")
        e.deal("10", "6", "10", "8")
        val open = hand(t, 10, app = "app.a")
        call(HttpMethod.Post, "/v1/hands/${open.bodyAsText().j().s("id")}/stand", t) // lose -> app.a 22
        win(e, t, "app.a") // 12
        err(hand(t, 13, app = "app.a"), HttpStatusCode.Conflict, "pool_low")
        e.deal("10", "6", "10", "8")
        assertEquals(HttpStatusCode.OK, hand(t, 10, app = "app.b").status) // app.b still has its seed 12
    }

    @Test fun poolsEndpoint() = env { e ->
        val t = login("a@x.com", "Zed")
        win(e, t, "app.a")
        val r = Json.parseToJsonElement(call(HttpMethod.Get, "/v1/pools?appIds=app.b,app.a,app.c", t).bodyAsText()).jsonArray
        assertEquals(listOf("app.b", "app.a", "app.c"), r.map { it.jsonObject.s("appId") })
        assertEquals(listOf(100, 90, 100), r.map { it.jsonObject.i("pool") })
        assertEquals(10, r[1].jsonObject.i("paidOutToday"))
        assertEquals(0, r[1].jsonObject.i("spentToday"))
        err(call(HttpMethod.Get, "/v1/pools?appIds=", t), HttpStatusCode.UnprocessableEntity, "bad_request")
        err(call(HttpMethod.Get, "/v1/pools", t), HttpStatusCode.UnprocessableEntity, "bad_request")
        err(call(HttpMethod.Get, "/v1/pools?appIds=${(1..21).joinToString(",")}", t), HttpStatusCode.UnprocessableEntity, "bad_request")
        err(call(HttpMethod.Get, "/v1/pools?appIds=a", null), HttpStatusCode.Unauthorized, "unauthorized")
    }

    @Test fun poolLiveFiltersByApp() = env { e ->
        val t = login("a@x.com", "Zed")
        val ws = createClient { install(io.ktor.client.plugins.websocket.WebSockets) }
        suspend fun io.ktor.websocket.WebSocketSession.next() =
            (incoming.receive() as io.ktor.websocket.Frame.Text).readText().j().getValue("inApp").jsonObject.i("pool")
        ws.webSocket("/v1/pool/live?token=$t&appId=app.b") {
            assertEquals(100, next())
            win(e, t, "app.a") // other pool: no push for this socket
            e.deal("10", "6", "10", "8")
            val id = hand(t, 10, app = "app.b").bodyAsText().j().s("id")
            call(HttpMethod.Post, "/v1/hands/$id/stand", t) // lose -> app.b 110
            assertEquals(110, next()) // first push is app.b's, not app.a's 90
        }
        ws.webSocket("/v1/pool/live?token=$t") { // aggregate: seed per pool with rows (a: 90, b: 110)
            assertEquals(200, next())
        }
    }

    @Test fun socialBasics() = env { e ->
        val t = login("a@x.com", "Zed")
        val friends = call(HttpMethod.Get, "/v1/friends", t).bodyAsText().j()
        val sug = friends.getValue("suggested").jsonArray
        assertTrue(sug.isNotEmpty()) // dev seed players
        val other = sug[0].jsonObject.s("userId")
        assertEquals(HttpStatusCode.NoContent, call(HttpMethod.Put, "/v1/friends/$other", t).status)
        assertEquals(other, call(HttpMethod.Get, "/v1/friends", t).bodyAsText().j().getValue("following").jsonArray[0].jsonObject.s("userId"))
        // test clock is 2027-01-15 08:00 UTC
        val stat = call(HttpMethod.Post, "/v1/stats/day", t, """{"day":"2027-01-15","usedMinutes":100,"savedMinutes":40,"underLimits":true}""")
        assertEquals(HttpStatusCode.NoContent, stat.status)
        val board = Json.parseToJsonElement(call(HttpMethod.Get, "/v1/board?scope=friends", t).bodyAsText()).jsonArray
        assertTrue(board.any { it.jsonObject.getValue("isMe").jsonPrimitive.boolean })
        assertEquals("http://x/invite/", call(HttpMethod.Get, "/v1/invite", t).bodyAsText().j().s("link").substringBeforeLast("/") + "/")
    }
}
