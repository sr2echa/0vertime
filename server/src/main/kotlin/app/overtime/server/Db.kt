package app.overtime.server

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.jetbrains.exposed.sql.*
import java.time.LocalDate
import java.util.UUID

object Users : Table("users") {
    val id = varchar("id", 36)
    val email = varchar("email", 254).uniqueIndex()
    val displayName = varchar("display_name", 64)
    val nameKey = varchar("name_key", 64).uniqueIndex() // lowercased displayName -> case-insensitive uniqueness
    val handCap = integer("hand_cap") // effective cap, 0 = none
    val nextHandCap = integer("next_hand_cap").nullable() // pending raise ...
    val nextCapAt = long("next_cap_at").nullable() // ... applies from this epoch ms
    val pausedUntil = long("paused_until").nullable()
    val tz = integer("tz_offset_minutes")
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
}

object LoginCodes : Table("login_codes") {
    val email = varchar("email", 254)
    val codeHash = varchar("code_hash", 64)
    val expiresAt = long("expires_at")
    val attempts = integer("attempts")
    override val primaryKey = PrimaryKey(email)
}

const val OPEN = "player_turn"
const val SETTLED = "settled"

object Hands : Table("hands") {
    val id = varchar("id", 36)
    val userId = varchar("user_id", 36)
    val appId = varchar("app_id", 128)
    val stake = integer("stake")
    val player = text("player") // JSON [Card]
    val dealer = text("dealer") // JSON [Card], full (hidden card is masked on output only)
    val state = varchar("state", 16)
    val outcome = varchar("outcome", 8).nullable()
    val delta = integer("delta").nullable() // player's view: win +stake, lose -stake
    val startedAt = long("started_at")
    val updatedAt = long("updated_at") // last action; abandonment clock
    val settledAt = long("settled_at").nullable()
    override val primaryKey = PrimaryKey(id)
    init {
        index(false, userId, startedAt)
        index(false, state, updatedAt)
    }
}

/** Append-only pool ledger. delta is the pool's change (lost hand +stake, won hand -stake). Per-app balance = seed + sum for that appId. */
object Ledger : Table("pool_ledger") {
    val id = long("id").autoIncrement()
    val userId = varchar("user_id", 36)
    val handId = varchar("hand_id", 36).uniqueIndex() // one row per settled hand
    val appId = varchar("app_id", 128).default("").index() // the pool this row belongs to; default only for pre-per-app rows
    val delta = integer("delta")
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
}

/** Single row; `SELECT ... FOR UPDATE` on it serializes everything that touches the ledger. */
object PoolLock : Table("pool_lock") {
    val id = integer("id")
    override val primaryKey = PrimaryKey(id)
}

object DayStats : Table("day_stats") {
    val userId = varchar("user_id", 36)
    val day = varchar("stat_day", 10)
    val used = integer("used_minutes")
    val saved = integer("saved_minutes")
    val underLimits = bool("under_limits")
    override val primaryKey = PrimaryKey(userId, day)
}

object Follows : Table("follows") {
    val follower = varchar("follower_id", 36)
    val followee = varchar("followee_id", 36)
    override val primaryKey = PrimaryKey(follower, followee)
}

fun connect(cfg: Config): org.jetbrains.exposed.sql.Database {
    val ds = HikariDataSource(HikariConfig().apply {
        jdbcUrl = cfg.dbUrl
        cfg.dbUser?.let { username = it }
        cfg.dbPassword?.let { password = it }
        maximumPoolSize = 10
        isAutoCommit = false
        transactionIsolation = "TRANSACTION_READ_COMMITTED"
    })
    val db = Database.connect(ds)
    org.jetbrains.exposed.sql.transactions.transaction(db) {
        // ponytail: create-if-missing + add-missing-columns instead of migrations; add Flyway for anything beyond new columns.
        SchemaUtils.createMissingTablesAndColumns(Users, LoginCodes, Hands, Ledger, PoolLock, DayStats, Follows)
        // Old ledger rows (no app_id) take their hand's app.
        exec("UPDATE pool_ledger SET app_id = (SELECT h.app_id FROM hands h WHERE h.id = pool_ledger.hand_id) WHERE app_id = ''")
        if (PoolLock.selectAll().empty()) PoolLock.insert { it[id] = 1 }
        if (cfg.dev) seedDev(System.currentTimeMillis())
    }
    return db
}

// ---- day math: a day runs 06:00 -> 06:00 in the user's local time (tz = minutes east of UTC) ----
private const val DAY_MS = 86_400_000L
private const val SIX_H = 6 * 3_600_000L

fun dayIndex(now: Long, tz: Int) = Math.floorDiv(now + tz * 60_000L - SIX_H, DAY_MS)
fun dayStart(idx: Long, tz: Int) = idx * DAY_MS + SIX_H - tz * 60_000L
fun dayKey(idx: Long): String = LocalDate.ofEpochDay(idx).toString()

fun Transaction.newUser(id: String, email: String, name: String, tz: Int, now: Long) = Users.insert {
    it[Users.id] = id
    it[Users.email] = email
    it[displayName] = name
    it[nameKey] = name.lowercase()
    it[handCap] = 3
    it[Users.tz] = tz
    it[createdAt] = now
}

/**
 * SEED DATA (OVERTIME_DEV=true only): fake players so the board and suggestions aren't empty.
 * Users are flagged by id prefix "seed-" / email "@seed.invalid". Their hands are history rows
 * only (no ledger entries), so they don't move the pool.
 */
fun Transaction.seedDev(now: Long) {
    val today = dayIndex(now, 0)
    listOf("Maya", "Jonas", "Priya", "Leo", "Ana").forEachIndexed { i, name ->
        val id = "seed-${name.lowercase()}"
        if (Users.selectAll().where { Users.id eq id }.empty()) {
            newUser(id, "$id@seed.invalid", name, 0, now)
            repeat(6 + i) { k ->
                val win = (k + i) % 3 != 0
                Hands.insert {
                    it[Hands.id] = UUID.randomUUID().toString()
                    it[userId] = id
                    it[appId] = "seed"
                    it[stake] = 5 + k
                    it[player] = "[]"
                    it[dealer] = "[]"
                    it[state] = SETTLED
                    it[outcome] = if (win) "win" else "lose"
                    it[delta] = if (win) 5 + k else -(5 + k)
                    it[startedAt] = now - k * 3_600_000L
                    it[updatedAt] = now - k * 3_600_000L
                    it[settledAt] = now - k * 3_600_000L
                }
            }
        }
        for (k in 0L..6L) DayStats.upsert {
            it[userId] = id
            it[day] = dayKey(today - k)
            it[used] = 150 + (i * 23 + k * 7).toInt() % 120
            it[saved] = 20 + (i * 17 + k * 11).toInt() % 90
            it[underLimits] = (i + k) % 4 != 0L
        }
    }
}
