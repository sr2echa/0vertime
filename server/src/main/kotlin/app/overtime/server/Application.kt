package app.overtime.server

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.http.*
import io.ktor.http.auth.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.forwardedheaders.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.Transaction
import org.jetbrains.exposed.sql.transactions.transaction
import org.slf4j.LoggerFactory
import java.util.Date
import kotlin.time.Duration.Companion.seconds

data class Config(
    val dev: Boolean,
    val port: Int,
    val jwtSecret: String,
    val dbUrl: String,
    val dbUser: String?,
    val dbPassword: String?,
    val poolSeed: Int,
    val publicUrl: String,
    val behindProxy: Boolean = false, // trust X-Forwarded-For (rate limiting sees the real client IP)
) {
    companion object {
        const val DEV_SECRET = "dev-only-secret-change-me-dev-only-secret"
        const val H2_OPTS = ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;LOCK_TIMEOUT=10000"

        fun fromEnv(): Config {
            val e = System.getenv()
            val dev = e["OVERTIME_DEV"] == "true"
            val secret = e["OVERTIME_JWT_SECRET"] ?: if (dev) DEV_SECRET else null
            require(secret != null && (dev || secret.length >= 32)) {
                "OVERTIME_JWT_SECRET (>= 32 chars) is required unless OVERTIME_DEV=true"
            }
            return Config(
                dev = dev,
                port = e["OVERTIME_PORT"]?.toInt() ?: 8080,
                jwtSecret = secret,
                dbUrl = e["OVERTIME_DB_URL"] ?: "jdbc:h2:file:./data/overtime$H2_OPTS",
                dbUser = e["OVERTIME_DB_USER"],
                dbPassword = e["OVERTIME_DB_PASSWORD"],
                poolSeed = e["OVERTIME_POOL_SEED"]?.toInt() ?: 5000,
                publicUrl = (e["OVERTIME_PUBLIC_URL"] ?: "http://localhost:8080").trimEnd('/'),
                behindProxy = e["OVERTIME_BEHIND_PROXY"] == "true",
            )
        }
    }
}

/** Everything the routes share. `now` and `engine` are injectable for tests. */
class App(
    val cfg: Config,
    val engine: Engine = Engine(),
    val now: () -> Long = System::currentTimeMillis,
) {
    val db = connect(cfg)
    val bus = MutableSharedFlow<String?>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val startThrottle = Throttle(max = 5, windowMs = 10 * 60_000)
    val algorithm: Algorithm = Algorithm.HMAC256(cfg.jwtSecret)
    val json = Json { ignoreUnknownKeys = true }

    fun token(userId: String): String = JWT.create().withIssuer("overtime").withSubject(userId)
        .withExpiresAt(Date(now() + 30L * 86_400_000)).sign(algorithm)

    suspend fun <T> tx(block: Transaction.() -> T): T = withContext(Dispatchers.IO) { transaction(db) { block() } }
}

@Serializable
data class ErrorBody(val error: String, val message: String)

class ApiError(val status: HttpStatusCode, val code: String, message: String) : RuntimeException(message)

fun fail(status: HttpStatusCode, code: String, message: String): Nothing = throw ApiError(status, code, message)
fun invalid(code: String, message: String): Nothing = fail(HttpStatusCode.UnprocessableEntity, code, message)

fun ApplicationCall.uid(): String = principal<JWTPrincipal>()!!.payload.subject

private val logger = LoggerFactory.getLogger("app.overtime.server")

fun main() {
    val cfg = Config.fromEnv()
    embeddedServer(Netty, port = cfg.port, host = "0.0.0.0") { module(App(cfg)) }.start(wait = true)
}

fun Application.module(app: App) {
    if (app.cfg.behindProxy) install(XForwardedHeaders)
    install(ContentNegotiation) { json(app.json) }
    install(WebSockets) { pingPeriod = 30.seconds }
    install(StatusPages) {
        exception<ApiError> { call, e -> call.respond(e.status, ErrorBody(e.code, e.message ?: e.code)) }
        exception<BadRequestException> { call, _ -> call.badBody() }
        exception<SerializationException> { call, _ -> call.badBody() }
        exception<io.ktor.server.plugins.ContentTransformationException> { call, _ -> call.badBody() }
        exception<Throwable> { call, e ->
            logger.error("unhandled", e) // stack trace stays in the log, never in the response
            call.respond(HttpStatusCode.InternalServerError, ErrorBody("server_error", "Something went wrong."))
        }
        status(HttpStatusCode.NotFound) { call, _ ->
            call.respond(HttpStatusCode.NotFound, ErrorBody("not_found", "Not found."))
        }
    }
    install(Authentication) {
        val unauthorized: suspend ApplicationCall.() -> Unit =
            { respond(HttpStatusCode.Unauthorized, ErrorBody("unauthorized", "Sign in required.")) }
        jwt("api") {
            verifier(JWT.require(app.algorithm).withIssuer("overtime").build())
            validate { c -> c.payload.subject?.let { JWTPrincipal(c.payload) } }
            challenge { _, _ -> call.unauthorized() }
        }
        jwt("ws") { // browsers/clients can't set headers on a WebSocket: token comes from ?token=
            authHeader { call -> call.request.queryParameters["token"]?.let { HttpAuthHeader.Single("Bearer", it) } }
            verifier(JWT.require(app.algorithm).withIssuer("overtime").build())
            validate { c -> c.payload.subject?.let { JWTPrincipal(c.payload) } }
            challenge { _, _ -> call.unauthorized() }
        }
    }
    routing {
        get("/health") { call.respondText("""{"ok":true}""", ContentType.Application.Json) }
        authRoutes(app)
        authenticate("api") {
            meRoutes(app)
            handRoutes(app)
            poolRoutes(app)
            socialRoutes(app)
        }
        authenticate("ws") {
            webSocket("/v1/pool/live") {
                val appId = call.request.queryParameters["appId"]?.takeIf { it.isNotBlank() }
                send(Frame.Text(app.tx { poolLiveJson(app, appId) }))
                // bus value = appId whose pool changed (null = phone pool only); unfiltered sockets get everything
                val pump = launch {
                    app.bus.collect { if (it == null || appId == null || it == appId) send(Frame.Text(app.tx { poolLiveJson(app, appId) })) }
                }
                try { for (f in incoming) { /* ignore client frames; loop ends on close */ } } finally { pump.cancel() }
            }
        }
    }
}

private suspend fun ApplicationCall.badBody() =
    respond(HttpStatusCode.BadRequest, ErrorBody("bad_request", "Malformed request body."))
