package app.overtime.server

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import java.time.LocalDate

@Serializable class StatDay(val day: String, val usedMinutes: Int, val savedMinutes: Int, val underLimits: Boolean)
@Serializable class Friend(val userId: String, val name: String, val savedWeek: Int, val netWeek: Int)
@Serializable class FriendsDto(val following: List<Friend>, val suggested: List<Friend>)
@Serializable class Record(val w: Int, val l: Int)

@Serializable
class Profile(
    val userId: String, val name: String, val savedWeek: Int, val netWeek: Int,
    val following: Boolean, val days: List<Int>, val underLimitsDays: Int, val record: Record,
)

@Serializable class BoardRow(val rank: Int, val userId: String, val name: String, val savedWeek: Int, val isMe: Boolean)
@Serializable class InviteDto(val link: String)

private const val SUGGESTED = 10
private const val BOARD_TOP = 20

private fun notFound(): Nothing = fail(HttpStatusCode.NotFound, "not_found", "No such user.")

/** The viewer's "last 7 days" window: [today-6 .. today] in their own 06:00 day boundaries. */
private class Week(now: Long, tz: Int) {
    val idx = dayIndex(now, tz)
    val fromKey = dayKey(idx - 6)
    val toKey = dayKey(idx)
    val fromMs = dayStart(idx - 6, tz)
}

private fun Transaction.savedWeek(w: Week): Map<String, Int> {
    val s = DayStats.saved.sum()
    return DayStats.select(DayStats.userId, s).where { (DayStats.day greaterEq w.fromKey) and (DayStats.day lessEq w.toKey) }
        .groupBy(DayStats.userId).associate { it[DayStats.userId] to (it[s] ?: 0) }
}

private fun Transaction.netWeek(w: Week): Map<String, Int> {
    val s = Hands.delta.sum()
    return Hands.select(Hands.userId, s).where { (Hands.state eq SETTLED) and (Hands.settledAt greaterEq w.fromMs) }
        .groupBy(Hands.userId).associate { it[Hands.userId] to (it[s] ?: 0) }
}

private fun Transaction.names(ids: Collection<String>?): Map<String, String> =
    Users.select(Users.id, Users.displayName).let { q -> if (ids == null) q else q.where { Users.id inList ids } }
        .associate { it[Users.id] to it[Users.displayName] }

private fun Transaction.following(uid: String): List<String> =
    Follows.selectAll().where { Follows.follower eq uid }.map { it[Follows.followee] }

fun Route.socialRoutes(app: App) {
    post("/v1/stats/day") {
        val b = call.receive<StatDay>()
        val uid = call.uid()
        val d = runCatching { LocalDate.parse(b.day) }.getOrNull() ?: invalid("bad_request", "day must be YYYY-MM-DD.")
        if (b.usedMinutes !in 0..1440 || b.savedMinutes !in 0..1440) invalid("bad_request", "Minutes must be 0-1440.")
        app.tx {
            val tz = userRow(uid)[Users.tz]
            val today = dayIndex(app.now(), tz)
            // Recent days only: stops junk rows and far-future entries.
            if (d.toEpochDay() !in (today - 30)..(today + 1)) invalid("bad_request", "Day out of range.")
            DayStats.upsert {
                it[userId] = uid
                it[day] = d.toString()
                it[used] = b.usedMinutes
                it[saved] = b.savedMinutes
                it[underLimits] = b.underLimits
            }
        }
        app.bus.tryEmit(null) // phone.pool may have moved
        call.respond(HttpStatusCode.NoContent)
    }

    get("/v1/friends") {
        val uid = call.uid()
        call.respond(app.tx {
            val w = Week(app.now(), userRow(uid)[Users.tz])
            val saved = savedWeek(w)
            val net = netWeek(w)
            val names = names(null) // ponytail: loads all users; push ranking into SQL if the table gets big
            val follows = following(uid).toSet()
            fun f(id: String) = Friend(id, names[id] ?: "", saved[id] ?: 0, net[id] ?: 0)
            FriendsDto(
                follows.filter { it in names }.map(::f).sortedByDescending { it.savedWeek },
                names.keys.filter { it != uid && it !in follows }.map(::f)
                    .sortedWith(compareByDescending<Friend> { it.savedWeek }.thenBy { it.name.lowercase() }).take(SUGGESTED),
            )
        })
    }

    put("/v1/friends/{userId}") {
        val uid = call.uid()
        val target = call.parameters["userId"]!!
        if (target == uid) invalid("bad_request", "You can't follow yourself.")
        app.tx {
            if (Users.selectAll().where { Users.id eq target }.empty()) notFound()
            Follows.insertIgnore { it[follower] = uid; it[followee] = target }
        }
        call.respond(HttpStatusCode.NoContent)
    }

    delete("/v1/friends/{userId}") {
        val uid = call.uid()
        val target = call.parameters["userId"]!!
        app.tx { Follows.deleteWhere { (follower eq uid) and (followee eq target) } }
        call.respond(HttpStatusCode.NoContent)
    }

    get("/v1/users/{userId}") {
        val uid = call.uid()
        val target = call.parameters["userId"]!!
        call.respond(app.tx {
            val t = Users.selectAll().where { Users.id eq target }.singleOrNull() ?: notFound()
            val w = Week(app.now(), userRow(uid)[Users.tz])
            val rows = DayStats.selectAll().where {
                (DayStats.userId eq target) and (DayStats.day greaterEq w.fromKey) and (DayStats.day lessEq w.toKey)
            }.associateBy { it[DayStats.day] }
            val days = (-6..0).map { rows[dayKey(w.idx + it)] }
            fun count(o: String) = Hands.selectAll().where { (Hands.userId eq target) and (Hands.outcome eq o) }.count().toInt()
            Profile(
                target, t[Users.displayName], days.sumOf { it?.get(DayStats.saved) ?: 0 }, netWeek(w)[target] ?: 0,
                !Follows.selectAll().where { (Follows.follower eq uid) and (Follows.followee eq target) }.empty(),
                days.map { it?.get(DayStats.saved) ?: 0 }, days.count { it?.get(DayStats.underLimits) == true },
                Record(count("win"), count("lose")),
            )
        })
    }

    get("/v1/board") {
        val uid = call.uid()
        val scope = call.request.queryParameters["scope"] ?: "all"
        if (scope != "all" && scope != "friends") invalid("bad_request", "scope must be all or friends.")
        call.respond(app.tx {
            val saved = savedWeek(Week(app.now(), userRow(uid)[Users.tz]))
            val names = names(if (scope == "all") null else following(uid) + uid) // ponytail: full scan, fine for small user counts
            val ranked = names.entries.map { (id, n) -> Triple(id, n, saved[id] ?: 0) }
                .sortedWith(compareByDescending<Triple<String, String, Int>> { it.third }.thenBy { it.second.lowercase() }.thenBy { it.first })
                .mapIndexed { i, (id, n, s) -> BoardRow(i + 1, id, n, s, id == uid) }
            ranked.take(BOARD_TOP) + ranked.drop(BOARD_TOP).filter { it.isMe }
        })
    }

    get("/v1/invite") { call.respond(InviteDto("${app.cfg.publicUrl}/invite/${call.uid()}")) }
}
