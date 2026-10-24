package app.overtime.server

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.*
import java.util.UUID

@Serializable class NewHand(val appId: String, val remainingMinutes: Int, val stakeMinutes: Int)

@Serializable
class HandDto(
    val id: String, val appId: String, val stake: Int, val state: String,
    val player: List<Card>, val dealer: List<Card>, val playerTotal: Int, val dealerTotal: Int?,
    val outcome: String?, val delta: Int?, val handsToday: Int,
)

@Serializable class InApp(val pool: Int, val spentToday: Int, val paidOutToday: Int)
@Serializable class Phone(val pool: Int, val savedToday: Int, val underLimitsPct: Int)
@Serializable class FeedItem(val text: String, val delta: Int)
@Serializable class PoolDto(val inApp: InApp, val phone: Phone, val feed: List<FeedItem>)
@Serializable class AppPool(val appId: String, val pool: Int, val spentToday: Int, val paidOutToday: Int)
@Serializable class PoolOnly(val pool: Int)
@Serializable class PoolLive(val inApp: PoolOnly, val phone: PoolOnly)

private const val ABANDON_MS = 15 * 60_000L
private const val MAX_STAKE = 1440

private val cardList = ListSerializer(Card.serializer())
private val J = Json

// ---- pool ----
/** One pool = seed + its ledger rows. appId == null: all pools that have rows (seed once per pool). */
fun Transaction.inAppPool(app: App, appId: String?): Int {
    val s = Ledger.delta.sum()
    if (appId != null) return app.cfg.poolSeed + (Ledger.select(s).where { Ledger.appId eq appId }.single()[s] ?: 0)
    val pools = Ledger.appId.countDistinct()
    val r = Ledger.select(s, pools).single()
    return app.cfg.poolSeed * r[pools].toInt() + (r[s] ?: 0)
}

/** (spent, paidOut) since [since]; one pool or all. */
private fun Transaction.flow(since: Long, appId: String?): Pair<Int, Int> {
    val gain = Ledger.delta.sum()
    fun total(gained: Boolean): Int = Ledger.select(gain).where {
        val q = (if (gained) Ledger.delta greater 0 else Ledger.delta less 0) and (Ledger.createdAt greaterEq since)
        if (appId != null) q and (Ledger.appId eq appId) else q
    }.single()[gain] ?: 0
    return total(true) to -total(false) // ledger delta is the pool's view
}

private fun ApplicationCall.appIdParam(): String? = request.queryParameters["appId"]?.also {
    if (it.isBlank() || it.length > 128) invalid("bad_request", "appId must be 1-128 chars.")
}

fun Transaction.phonePool(): Int {
    val s = DayStats.saved.sum()
    return DayStats.select(s).where { DayStats.underLimits eq true }.single()[s] ?: 0
}

fun Transaction.poolLiveJson(app: App, appId: String?): String =
    app.json.encodeToString(PoolLive.serializer(), PoolLive(PoolOnly(inAppPool(app, appId)), PoolOnly(phonePool())))

/** Call after commit. The bus carries which pool changed (null = phone pool only); sockets render their own snapshot. */
private fun App.publishPool(apps: Set<String>) { apps.forEach { bus.tryEmit(it) } }

// ---- hand persistence ----
/** Global lock: pool checks and settlements must not interleave. ponytail: one row lock is fine at this scale. */
private fun Transaction.lock() { PoolLock.selectAll().forUpdate().toList() }

private fun roundOf(h: ResultRow) = Round(
    J.decodeFromString(cardList, h[Hands.player]), J.decodeFromString(cardList, h[Hands.dealer]),
    h[Hands.outcome]?.let(Outcome::valueOf),
)

/** Settles in the same transaction as the ledger append, so hand and pool can't disagree. */
private fun Transaction.settle(h: ResultRow, r: Round, now: Long) {
    val stake = h[Hands.stake]
    val delta = when (r.outcome!!) { Outcome.win -> stake; Outcome.lose -> -stake; Outcome.push -> 0 }
    Hands.update({ Hands.id eq h[Hands.id] }) {
        it[player] = J.encodeToString(cardList, r.player)
        it[dealer] = J.encodeToString(cardList, r.dealer)
        it[state] = SETTLED
        it[outcome] = r.outcome.name
        it[Hands.delta] = delta
        it[updatedAt] = now
        it[settledAt] = now
    }
    if (delta != 0) Ledger.insert {
        it[userId] = h[Hands.userId]
        it[handId] = h[Hands.id]
        it[Ledger.delta] = -delta
        it[Ledger.appId] = h[Hands.appId]
        it[createdAt] = now
    }
}

/** Open hands idle for 15 min (any user's) settle as a loss. Returns the appIds whose pools changed. */
private fun Transaction.sweep(now: Long): Set<String> {
    val stale = Hands.selectAll().where { (Hands.state eq OPEN) and (Hands.updatedAt less now - ABANDON_MS) }.toList()
    stale.forEach { settle(it, roundOf(it).copy(outcome = Outcome.lose), now) }
    return stale.map { it[Hands.appId] }.toSet()
}

private fun Transaction.dto(id: String, uid: String, tz: Int, now: Long): HandDto {
    val h = Hands.selectAll().where { Hands.id eq id }.single()
    val p = J.decodeFromString(cardList, h[Hands.player])
    val d = J.decodeFromString(cardList, h[Hands.dealer])
    val done = h[Hands.state] == SETTLED
    return HandDto(
        id, h[Hands.appId], h[Hands.stake], h[Hands.state], p,
        if (done) d else listOf(d[0], HIDDEN), // hole card never leaves the server while the hand is open
        total(p), if (done) total(d) else null, h[Hands.outcome], h[Hands.delta], handsToday(uid, tz, now),
    )
}

private fun Transaction.openHand(uid: String) =
    Hands.selectAll().where { (Hands.userId eq uid) and (Hands.state eq OPEN) }.singleOrNull()

fun Route.handRoutes(app: App) {
    post("/v1/hands") {
        val b = call.receive<NewHand>()
        val uid = call.uid()
        if (b.appId.isBlank() || b.appId.length > 128) invalid("bad_request", "appId is required.")
        if (b.stakeMinutes < 1 || b.stakeMinutes > b.remainingMinutes || b.stakeMinutes > MAX_STAKE)
            invalid("bad_stake", "Commit between 1 and your remaining minutes.")
        var changed = emptySet<String>()
        val out = app.tx {
            lock()
            val now = app.now()
            changed = sweep(now)
            val u = userRow(uid)
            val tz = u[Users.tz]
            if ((u[Users.pausedUntil] ?: 0) > now) fail(HttpStatusCode.Forbidden, "paused", "Hands are paused.")
            if (openHand(uid) != null) fail(HttpStatusCode.Conflict, "hand_open", "Finish your open hand first.")
            val cap = effectiveCap(u, now)
            if (cap != 0 && handsToday(uid, tz, now) >= cap) fail(HttpStatusCode.Forbidden, "hand_cap", "Daily hand limit reached.")
            // Stakes of other open hands are reserved so concurrent wins can't push the pool negative.
            val st = Hands.stake.sum()
            val reserved = Hands.select(st).where { (Hands.state eq OPEN) and (Hands.appId eq b.appId) }.single()[st] ?: 0
            if (inAppPool(app, b.appId) - reserved < b.stakeMinutes) fail(HttpStatusCode.Conflict, "pool_low", "The pool is too low for that commit.")

            val r = app.engine.deal()
            val id = UUID.randomUUID().toString()
            Hands.insert {
                it[Hands.id] = id
                it[userId] = uid
                it[appId] = b.appId
                it[stake] = b.stakeMinutes
                it[player] = J.encodeToString(cardList, r.player)
                it[dealer] = J.encodeToString(cardList, r.dealer)
                it[state] = OPEN
                it[startedAt] = now
                it[updatedAt] = now
            }
            if (r.settled) { settle(Hands.selectAll().where { Hands.id eq id }.single(), r, now); changed += b.appId }
            dto(id, uid, tz, now)
        }
        app.publishPool(changed)
        call.respond(out)
    }

    get("/v1/hands/open") {
        val uid = call.uid()
        var changed = emptySet<String>()
        val out = app.tx {
            lock()
            val now = app.now()
            changed = sweep(now)
            openHand(uid)?.let { dto(it[Hands.id], uid, userRow(uid)[Users.tz], now) }
        }
        app.publishPool(changed)
        if (out == null) fail(HttpStatusCode.NotFound, "no_open_hand", "No open hand.") else call.respond(out)
    }

    post("/v1/hands/{id}/hit") { act(app, call) { app.engine.hit(it) } }
    post("/v1/hands/{id}/stand") { act(app, call) { app.engine.stand(it) } }
}

/** Shared hit/stand flow. A hand that's already settled (incl. timed out) is returned as-is, never re-played. */
private suspend fun act(app: App, call: ApplicationCall, play: (Round) -> Round) {
    val uid = call.uid()
    val hid = call.parameters["id"]!!
    var changed = emptySet<String>()
    val out = app.tx {
        lock()
        val now = app.now()
        changed = sweep(now)
        val h = Hands.selectAll().where { (Hands.id eq hid) and (Hands.userId eq uid) }.singleOrNull()
            ?: fail(HttpStatusCode.NotFound, "not_found", "No such hand.")
        if (h[Hands.state] == OPEN) {
            val r = play(roundOf(h))
            if (r.settled) settle(h, r, now) else Hands.update({ Hands.id eq hid }) {
                it[player] = J.encodeToString(cardList, r.player)
                it[updatedAt] = now
            }
            if (r.settled) changed += h[Hands.appId]
        }
        dto(hid, uid, userRow(uid)[Users.tz], now)
    }
    app.publishPool(changed)
    call.respond(out)
}

fun Route.poolRoutes(app: App) {
    get("/v1/pool") {
        val uid = call.uid()
        val appId = call.appIdParam()
        var changed = emptySet<String>()
        val out = app.tx {
            lock()
            val now = app.now()
            changed = sweep(now)
            val tz = userRow(uid)[Users.tz]
            val idx = dayIndex(now, tz)
            val (spent, paid) = flow(dayStart(idx, tz), appId)
            val today = DayStats.selectAll().where { DayStats.day eq dayKey(idx) }.toList()
            val under = today.filter { it[DayStats.underLimits] }
            val feedQ = Ledger.join(Users, JoinType.INNER, Ledger.userId, Users.id).selectAll()
            if (appId != null) feedQ.andWhere { Ledger.appId eq appId }
            val feed = feedQ.orderBy(Ledger.id, SortOrder.DESC).limit(10).map {
                val n = it[Users.displayName]
                val d = it[Ledger.delta]
                // Ledger delta is the pool's view: positive = a hand was lost.
                FeedItem(if (d > 0) "$n spent $d min on a hand" else "$n earned a ${-d} min bonus", d)
            }
            PoolDto(
                InApp(inAppPool(app, appId), spent, paid),
                Phone(phonePool(), under.sumOf { it[DayStats.saved] }, if (today.isEmpty()) 0 else under.size * 100 / today.size),
                feed,
            )
        }
        app.publishPool(changed)
        call.respond(out)
    }

    get("/v1/pools") {
        val uid = call.uid()
        val ids = call.request.queryParameters["appIds"].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (ids.isEmpty() || ids.size > 20 || ids.any { it.length > 128 }) invalid("bad_request", "appIds must be 1-20 comma-separated ids.")
        var changed = emptySet<String>()
        val out = app.tx {
            lock()
            val now = app.now()
            changed = sweep(now)
            val tz = userRow(uid)[Users.tz]
            val since = dayStart(dayIndex(now, tz), tz)
            ids.map { id -> flow(since, id).let { (spent, paid) -> AppPool(id, inAppPool(app, id), spent, paid) } }
        }
        app.publishPool(changed)
        call.respond(out)
    }
}
