package app.overtime.server

import io.ktor.http.*
import io.ktor.server.plugins.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.exceptions.ExposedSQLException
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.plus
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@Serializable class StartReq(val email: String)
@Serializable class StartRes(val sent: Boolean, val devCode: String? = null) // default null => omitted unless set
@Serializable class VerifyReq(val email: String, val code: String, val displayName: String, val tzOffsetMinutes: Int)
@Serializable class VerifyRes(val token: String, val user: MeDto)
@Serializable class PatchMe(val displayName: String? = null, val handCap: Int? = null, val tzOffsetMinutes: Int? = null)
@Serializable class PauseReq(val duration: String)

// Explicit nulls must serialize (pausedUntil), so no defaults here.
@Serializable
class MeDto(val id: String, val displayName: String, val handCap: Int, val handsToday: Int, val pausedUntil: Long?, val tzOffsetMinutes: Int)

private const val CODE_TTL_MS = 10 * 60_000L
private const val MAX_ATTEMPTS = 5
private val rng = SecureRandom()
private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

/** Sliding-window limiter. ponytail: in-memory, per instance; move to Redis/DB if the server is ever scaled out. */
class Throttle(private val max: Int, private val windowMs: Long) {
    private val hits = ConcurrentHashMap<String, ArrayDeque<Long>>()

    fun allow(key: String, now: Long): Boolean {
        if (hits.size > 10_000) hits.entries.removeIf { (_, q) -> synchronized(q) { (q.lastOrNull() ?: 0) < now - windowMs } }
        val q = hits.computeIfAbsent(key) { ArrayDeque() }
        synchronized(q) {
            while (q.firstOrNull()?.let { it <= now - windowMs } == true) q.removeFirst()
            if (q.size >= max) return false
            q.addLast(now)
            return true
        }
    }
}

/** HMAC (keyed with the server secret) so a leaked table can't be reversed without it. */
private fun digest(app: App, email: String, code: String): String =
    Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(app.cfg.jwtSecret.toByteArray(), "HmacSHA256"))
        doFinal("$email:$code".toByteArray()).joinToString("") { "%02x".format(it) }
    }

fun cleanName(raw: String): String {
    val n = raw.trim()
    if (n.codePointCount(0, n.length) !in 2..14 || n.any { it.isISOControl() }) invalid("bad_name", "Display name must be 2-14 characters.")
    return n
}

fun checkTz(tz: Int) { if (tz !in -840..840) invalid("bad_request", "tzOffsetMinutes out of range.") }

// ---- shared user helpers ----
fun Transaction.userRow(uid: String): ResultRow =
    Users.selectAll().where { Users.id eq uid }.singleOrNull() ?: fail(HttpStatusCode.Unauthorized, "unauthorized", "Unknown user.")

fun effectiveCap(u: ResultRow, now: Long): Int {
    val next = u[Users.nextHandCap]
    return if (next != null && now >= u[Users.nextCapAt]!!) next else u[Users.handCap]
}

fun Transaction.handsToday(uid: String, tz: Int, now: Long): Int =
    Hands.selectAll().where { (Hands.userId eq uid) and (Hands.startedAt greaterEq dayStart(dayIndex(now, tz), tz)) }.count().toInt()

fun Transaction.meOf(uid: String, now: Long): MeDto {
    val u = userRow(uid)
    val tz = u[Users.tz]
    return MeDto(
        uid, u[Users.displayName], effectiveCap(u, now), handsToday(uid, tz, now),
        u[Users.pausedUntil]?.takeIf { it > now }, tz,
    )
}

private fun nameTaken(): Nothing = fail(HttpStatusCode.Conflict, "name_taken", "That name is taken.")

fun Route.authRoutes(app: App) {
    post("/v1/auth/start") {
        val email = call.receive<StartReq>().email.trim().lowercase()
        if (email.length > 254 || !EMAIL.matches(email)) invalid("bad_email", "Enter a valid email.")
        val now = app.now()
        if (!app.startThrottle.allow("${call.request.origin.remoteAddress}|$email", now))
            fail(HttpStatusCode.TooManyRequests, "rate_limited", "Too many code requests. Try again later.")
        val code = "%06d".format(rng.nextInt(1_000_000))
        app.tx {
            LoginCodes.upsert { // a new code replaces any previous one and resets attempts
                it[LoginCodes.email] = email
                it[codeHash] = digest(app, email, code)
                it[expiresAt] = now + CODE_TTL_MS
                it[attempts] = 0
            }
        }
        // ponytail: no mail provider wired yet; outside dev the code is stored but not delivered.
        if (app.cfg.dev) call.application.environment.log.info("DEV login code for {}: {}", email, code)
        call.respond(StartRes(true, if (app.cfg.dev) code else null))
    }

    post("/v1/auth/verify") {
        val b = call.receive<VerifyReq>()
        val email = b.email.trim().lowercase()
        checkTz(b.tzOffsetMinutes)
        val now = app.now()
        val res = app.tx {
            val row = LoginCodes.selectAll().where { LoginCodes.email eq email }.forUpdate().singleOrNull()
            if (row == null || row[LoginCodes.expiresAt] < now || row[LoginCodes.attempts] >= MAX_ATTEMPTS) return@tx null
            LoginCodes.update({ LoginCodes.email eq email }) { it[attempts] = attempts + 1 } // spent even on success: <= 5 tries total
            val ok = MessageDigest.isEqual(digest(app, email, b.code.trim()).toByteArray(), row[LoginCodes.codeHash].toByteArray())
            if (!ok) return@tx null
            val existing = Users.selectAll().where { Users.email eq email }.singleOrNull()
            val uid = existing?.get(Users.id) ?: run {
                val name = cleanName(b.displayName)
                if (!Users.selectAll().where { Users.nameKey eq name.lowercase() }.empty()) nameTaken() // thrown => attempt not burned, code kept
                val id = UUID.randomUUID().toString()
                try { newUser(id, email, name, b.tzOffsetMinutes, now) } catch (e: ExposedSQLException) { nameTaken() }
                id
            }
            LoginCodes.deleteWhere { LoginCodes.email eq email }
            uid to meOf(uid, now)
        } ?: fail(HttpStatusCode.Unauthorized, "bad_code", "That code is wrong or expired.")
        call.respond(VerifyRes(app.token(res.first), res.second))
    }
}

fun Route.meRoutes(app: App) {
    get("/v1/me") { call.respond(app.tx { meOf(call.uid(), app.now()) }) }

    patch("/v1/me") {
        val b = call.receive<PatchMe>()
        val uid = call.uid()
        val now = app.now()
        b.handCap?.let { if (it !in setOf(0, 1, 3, 5)) invalid("bad_request", "handCap must be 0, 1, 3 or 5.") }
        b.tzOffsetMinutes?.let(::checkTz)
        val name = b.displayName?.let(::cleanName)
        call.respond(app.tx {
            val u = userRow(uid)
            if (name != null && !Users.selectAll().where { (Users.nameKey eq name.lowercase()) and (Users.id neq uid) }.empty()) nameTaken()
            val oldTz = u[Users.tz]
            val newTz = b.tzOffsetMinutes ?: oldTz
            // A tz edit must not move the 06:00 boundary to reset today's hand count.
            if (newTz != oldTz && handsToday(uid, newTz, now) < handsToday(uid, oldTz, now))
                fail(HttpStatusCode.Conflict, "tz_locked", "Time zone can't change while it would reset today's hands.")
            val eff = effectiveCap(u, now)
            // 0 (no cap) ranks highest. Lowering/equal applies now; raising is deferred to the next day boundary.
            fun rank(c: Int) = if (c == 0) Int.MAX_VALUE else c
            try {
                Users.update({ Users.id eq uid }) {
                    if (name != null) { it[displayName] = name; it[nameKey] = name.lowercase() }
                    it[tz] = newTz
                    b.handCap?.let { cap ->
                        if (rank(cap) <= rank(eff)) {
                            it[handCap] = cap; it[nextHandCap] = null; it[nextCapAt] = null
                        } else {
                            // later of the two tz boundaries, so a tz edit can't shorten the wait
                            val at = maxOf(dayStart(dayIndex(now, oldTz) + 1, oldTz), dayStart(dayIndex(now, newTz) + 1, newTz))
                            it[handCap] = eff; it[nextHandCap] = cap; it[nextCapAt] = at
                        }
                    }
                }
            } catch (e: ExposedSQLException) { nameTaken() }
            meOf(uid, now)
        })
    }

    post("/v1/me/pause") {
        val ms = when (call.receive<PauseReq>().duration) {
            "24h" -> 86_400_000L
            "7d" -> 7 * 86_400_000L
            "30d" -> 30 * 86_400_000L
            else -> invalid("bad_request", "duration must be 24h, 7d or 30d.")
        }
        val uid = call.uid()
        val now = app.now()
        call.respond(app.tx {
            val u = userRow(uid)
            // never shorten: keep the later end (a shorter request is a no-op)
            val until = maxOf(now + ms, u[Users.pausedUntil] ?: 0)
            Users.update({ Users.id eq uid }) { it[pausedUntil] = until }
            meOf(uid, now)
        })
    }
}
