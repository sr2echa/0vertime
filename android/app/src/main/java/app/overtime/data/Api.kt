package app.overtime.data

import app.overtime.BuildConfig
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.*
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// ---- DTOs, mirror docs/api/contract.md -------------------------------------------------------
@Serializable data class Card(val r: String, val s: String)
@Serializable data class Me(val id: String, val displayName: String, val handCap: Int, val handsToday: Int, val pausedUntil: Long? = null, val tzOffsetMinutes: Int = 0)
@Serializable data class AuthStart(val sent: Boolean = true, val devCode: String? = null)
@Serializable data class AuthResult(val token: String, val user: Me)
@Serializable data class Hand(
    val id: String, val appId: String, val stake: Int, val state: String,
    val player: List<Card>, val dealer: List<Card>, val playerTotal: Int, val dealerTotal: Int? = null,
    val outcome: String? = null, val delta: Int? = null, val handsToday: Int = 0,
)
@Serializable data class PoolIn(val pool: Long, val spentToday: Long = 0, val paidOutToday: Long = 0)
@Serializable data class PoolPhone(val pool: Long, val savedToday: Long = 0, val underLimitsPct: Int = 0)
@Serializable data class PoolRow(val appId: String, val pool: Long, val spentToday: Long = 0, val paidOutToday: Long = 0)
@Serializable data class FeedItem(val text: String, val delta: Int)
@Serializable data class Pool(val inApp: PoolIn, val phone: PoolPhone, val feed: List<FeedItem> = emptyList())
@Serializable data class Friend(val userId: String, val name: String, val savedWeek: Int, val netWeek: Int)
@Serializable data class Friends(val following: List<Friend>, val suggested: List<Friend>)
@Serializable data class Record(val w: Int, val l: Int)
@Serializable data class Profile(
    val userId: String, val name: String, val savedWeek: Int, val netWeek: Int, val following: Boolean,
    val days: List<Int>, val underLimitsDays: Int, val record: Record,
)
@Serializable data class BoardRow(val rank: Int, val userId: String, val name: String, val savedWeek: Int, val isMe: Boolean)
@Serializable data class Invite(val link: String)
@Serializable data class LiveIn(val pool: Long)
@Serializable data class Live(val inApp: LiveIn, val phone: LiveIn)
@Serializable private data class ErrBody(val error: String = "error", val message: String = "")

class ApiError(val code: String, override val message: String, val status: Int) : Exception(message)

class Api(private val store: Store, private val base: String = BuildConfig.API_BASE) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val http = HttpClient(OkHttp) {
        install(ContentNegotiation) { json(json) }
        install(WebSockets)
        expectSuccess = false
    }

    private fun HttpRequestBuilder.auth() { store.state.value.token?.let { header("Authorization", "Bearer $it") } }

    private suspend fun check(r: HttpResponse): HttpResponse {
        if (r.status.isSuccess()) return r
        val e = runCatching { r.body<ErrBody>() }.getOrDefault(ErrBody())
        throw ApiError(e.error, e.message.ifBlank { "Something went wrong. Try again." }, r.status.value)
    }

    private suspend inline fun <reified T> get(path: String): T = check(http.get("$base$path") { auth() }).body()
    private suspend inline fun <reified T> post(path: String, body: Any? = null): T =
        check(http.post("$base$path") { auth(); if (body != null) { contentType(ContentType.Application.Json); setBody(body) } }).body()

    @Serializable private class EmailBody(val email: String)
    @Serializable private class VerifyBody(val email: String, val code: String, val displayName: String, val tzOffsetMinutes: Int)
    @Serializable private class PatchBody(val displayName: String? = null, val handCap: Int? = null, val tzOffsetMinutes: Int? = null)
    @Serializable private class PauseBody(val duration: String)
    @Serializable private class HandBody(val appId: String, val remainingMinutes: Int, val stakeMinutes: Int)
    @Serializable private class DayBody(val day: String, val usedMinutes: Int, val savedMinutes: Int, val underLimits: Boolean)

    suspend fun authStart(email: String): AuthStart = post("/v1/auth/start", EmailBody(email))
    suspend fun authVerify(email: String, code: String, name: String, tz: Int): AuthResult = post("/v1/auth/verify", VerifyBody(email, code, name, tz))
    suspend fun me(): Me = get("/v1/me")
    suspend fun setCap(cap: Int): Me = check(http.patch("$base/v1/me") { auth(); contentType(ContentType.Application.Json); setBody(PatchBody(handCap = cap)) }).body()
    suspend fun setTz(tz: Int): Me = check(http.patch("$base/v1/me") { auth(); contentType(ContentType.Application.Json); setBody(PatchBody(tzOffsetMinutes = tz)) }).body()
    suspend fun pause(duration: String): Me = post("/v1/me/pause", PauseBody(duration))
    suspend fun openHand(): Hand? = try { get<Hand>("/v1/hands/open") } catch (e: ApiError) { if (e.status == 404) null else throw e }
    suspend fun deal(appId: String, remaining: Int, stake: Int): Hand = post("/v1/hands", HandBody(appId, remaining, stake))
    suspend fun hit(id: String): Hand = post("/v1/hands/$id/hit")
    suspend fun stand(id: String): Hand = post("/v1/hands/$id/stand")
    /** One app's pool, or the aggregate when `appId` is null. */
    suspend fun pool(appId: String? = null): Pool = get(if (appId == null) "/v1/pool" else "/v1/pool?appId=${java.net.URLEncoder.encode(appId, "UTF-8")}")
    suspend fun pools(appIds: List<String>): List<PoolRow> = if (appIds.isEmpty()) emptyList() else get("/v1/pools?appIds=${java.net.URLEncoder.encode(appIds.take(20).joinToString(","), "UTF-8")}")
    suspend fun friends(): Friends = get("/v1/friends")
    suspend fun follow(id: String) { check(http.put("$base/v1/friends/$id") { auth() }) }
    suspend fun unfollow(id: String) { check(http.delete("$base/v1/friends/$id") { auth() }) }
    suspend fun profile(id: String): Profile = get("/v1/users/$id")
    suspend fun board(scope: String): List<BoardRow> = get("/v1/board?scope=$scope")
    suspend fun invite(): Invite = get("/v1/invite")
    suspend fun reportDay(day: String, used: Int, saved: Int, under: Boolean) {
        check(http.post("$base/v1/stats/day") { auth(); contentType(ContentType.Application.Json); setBody(DayBody(day, used, saved, under)) })
    }

    /** Live pool ticks; returns when the socket closes (caller retries). */
    suspend fun poolLive(appId: String?, onTick: (Live) -> Unit) {
        val token = store.state.value.token ?: return
        val ws = base.replaceFirst("http", "ws")
        http.webSocket("$ws/v1/pool/live?token=$token" + (appId?.let { "&appId=${java.net.URLEncoder.encode(it, "UTF-8")}" } ?: "")) {
            for (f in incoming) if (f is Frame.Text) runCatching { onTick(json.decodeFromString<Live>(f.readText())) }
        }
    }
}
