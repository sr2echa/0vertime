package app.overtime.ui

import android.app.Application
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.overtime.BuildConfig
import app.overtime.OvertimeApp
import app.overtime.core.Blackjack
import app.overtime.core.Day
import app.overtime.core.fmtMin
import app.overtime.data.*
import app.overtime.enforce.WatcherService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

enum class Screen {
    splash, intro1, intro2, limit, apps, appLimits, essentials, permIntro, permUsage, permOverlay, permAdmin, permNotif, permCheck, ready,
    home, app, warn, locked, playIntro, account, play, friend, bet, hand, win, lose, cooloff, settings,
}

val ONBOARDING = listOf(
    Screen.splash, Screen.intro1, Screen.intro2, Screen.limit, Screen.apps, Screen.appLimits, Screen.essentials,
    Screen.permIntro, Screen.permUsage, Screen.permOverlay, Screen.permAdmin, Screen.permNotif, Screen.permCheck, Screen.ready,
)

val PLAY_GROUP = setOf(Screen.play, Screen.playIntro, Screen.account, Screen.friend, Screen.bet, Screen.hand, Screen.win, Screen.lose, Screen.cooloff)
val HOME_GROUP = setOf(Screen.home, Screen.app, Screen.warn, Screen.locked)

class HandResult(val outcome: String, val stake: Int, val pkg: String)

class AppViewModel(private val application: Application) : AndroidViewModel(application) {
    private val ot = application as OvertimeApp
    private val store = ot.store
    private val api = ot.api
    val state: StateFlow<State> = store.state

    // ---- navigation ---------------------------------------------------------------------------
    var screen by mutableStateOf(if (store.state.value.onboarded) Screen.home else Screen.splash); private set
    private var settingsBack = Screen.home
    var curPkg by mutableStateOf<String?>(null); private set
    var fromSettings by mutableStateOf(false); private set

    fun go(s: Screen) {
        screen = s; denied = false; fromSettings = false
        when (s) {
            Screen.apps -> ensureApps()
            Screen.play -> enterPlay()
            Screen.app -> loadHistory()
            Screen.friend, Screen.account, Screen.playIntro -> {}
            else -> {}
        }
    }

    fun nextOnboarding() { go(ONBOARDING.getOrNull(ONBOARDING.indexOf(screen) + 1) ?: Screen.home) }

    fun finishOnboarding() {
        store.update { it.copy(onboarded = true) }
        ot.closeDayIfNeeded()
        WatcherService.start(application)
        go(Screen.home)
    }

    fun openApp(pkg: String) { curPkg = pkg; go(Screen.app) }
    fun openWarn(pkg: String) { curPkg = pkg; screen = Screen.warn }
    fun openSettings(from: Screen) { settingsBack = from; screen = Screen.settings }
    fun settingsBack() { go(if (settingsBack == Screen.settings || settingsBack == Screen.permCheck) Screen.home else settingsBack) }
    fun openPermCheck() { screen = Screen.permCheck; fromSettings = true; denied = false; refreshPerms() }

    fun tab(home: Boolean) = go(if (home) Screen.home else if (state.value.introSeen) Screen.play else Screen.playIntro)
    fun startPlaying() { store.update { it.copy(introSeen = true) }; go(Screen.play) }

    /** System back. Returns true when handled here. */
    fun back(): Boolean {
        val i = ONBOARDING.indexOf(screen)
        when {
            screen == Screen.permCheck && fromSettings -> go(Screen.settings)
            i > 0 && screen != Screen.ready -> go(ONBOARDING[i - 1])
            screen == Screen.ready -> go(Screen.permCheck)
            screen in setOf(Screen.app, Screen.warn, Screen.locked) -> go(Screen.home)
            screen == Screen.settings -> settingsBack()
            screen == Screen.account -> go(if (state.value.introSeen) Screen.play else Screen.playIntro)
            screen == Screen.playIntro -> go(Screen.home)
            screen == Screen.friend -> { playTab = "friends"; go(Screen.play) }
            screen in setOf(Screen.bet, Screen.win, Screen.lose, Screen.cooloff) -> go(Screen.play)
            screen == Screen.hand -> {} // a dealt hand is finished, not abandoned
            screen == Screen.play -> go(Screen.home)
            else -> return false
        }
        return true
    }

    // ---- permissions --------------------------------------------------------------------------
    var perms by mutableStateOf(Perm.entries.associateWith { false }); private set
    var asked by mutableStateOf(emptySet<Perm>()); private set
    var denied by mutableStateOf(false); private set
    private var pending: Perm? = null
    var launchIntent: ((Intent) -> Unit)? = null
    var askNotifications: (() -> Unit)? = null

    fun refreshPerms() { perms = Perm.entries.associateWith { Perms.granted(application, it) } }

    fun requestPerm(p: Perm) {
        pending = p; asked = asked + p
        if (p == Perm.NOTIF && android.os.Build.VERSION.SDK_INT >= 33) askNotifications?.invoke()
        else launchIntent?.invoke(Perms.intent(application, p))
    }

    /** Called when the app returns from a system permission screen or prompt. */
    fun onPermReturn() {
        refreshPerms()
        val p = pending ?: return
        pending = null
        val ok = perms[p] == true
        denied = !ok && p != Perm.NOTIF
        val own = mapOf(Perm.USAGE to Screen.permUsage, Perm.OVERLAY to Screen.permOverlay, Perm.ADMIN to Screen.permAdmin, Perm.NOTIF to Screen.permNotif)[p]
        if (screen == own && (ok || p == Perm.NOTIF)) nextOnboarding()
    }

    fun skipNotifications() { asked = asked + Perm.NOTIF; nextOnboarding() }

    val requiredOk get() = Perms.required.all { perms[it] == true }

    // ---- usage polling ------------------------------------------------------------------------
    var usedSec by mutableStateOf(emptyMap<String, Int>()); private set
    var usageOk by mutableStateOf(false); private set
    private var poll: Job? = null

    fun onStart() {
        ot.closeDayIfNeeded(); refreshPerms()
        state.value.localHand?.let { if (System.currentTimeMillis() - it.startedAt > ABANDON_MS) abandonLocal(it) }
        if (store.state.value.onboarded) WatcherService.start(application)
        poll?.cancel()
        poll = viewModelScope.launch {
            while (true) {
                usageOk = hasUsageAccess(application)
                if (usageOk) usedSec = withContext(kotlinx.coroutines.Dispatchers.Default) { ot.usage.refresh().seconds }
                delay(2000)
            }
        }
    }

    fun onStop() { poll?.cancel() }

    fun used(a: AppCfg): Int = (usedSec[a.pkg] ?: 0) + (state.value.debugUsedSec[a.pkg] ?: 0)
    fun usedMin(a: AppCfg): Int = used(a) / 60
    fun limitMin(a: AppCfg): Int = state.value.effLimit(a)
    fun remMin(a: AppCfg): Int = ceil(max(0, limitMin(a) * 60 - used(a)) / 60.0).toInt()
    fun onApps(): List<AppCfg> = state.value.apps.filter { it.on && it.appliesToday() }
    fun cfg(pkg: String?): AppCfg? = state.value.apps.firstOrNull { it.pkg == pkg }

    // ---- onboarding / app config --------------------------------------------------------------
    var candidates by mutableStateOf(emptyList<Candidate>()); private set

    private fun ensureApps() {
        viewModelScope.launch {
            val list = withContext(kotlinx.coroutines.Dispatchers.Default) { Catalog.candidates(application) }
            candidates = list
            store.update { s ->
                val known = s.apps.associateBy { it.pkg }
                s.copy(apps = list.map { c -> known[c.pkg] ?: AppCfg(c.pkg, c.name, s.defLimit, c.defaultOn) })
            }
        }
    }

    fun setDefaultLimit(m: Int) = store.update { s -> val n = m.coerceIn(15, 240); s.copy(defLimit = n, apps = s.apps.map { it.copy(limit = n) }) }
    fun toggleApp(pkg: String) = patchApp(pkg) { it.copy(on = !it.on) }
    fun patchApp(pkg: String, f: (AppCfg) -> AppCfg) = store.update { s -> s.copy(apps = s.apps.map { if (it.pkg == pkg) f(it) else it }) }
    fun tune(pkg: String, delta: Int) = patchApp(pkg) { it.copy(limit = (it.limit + delta).coerceIn(5, 480)) }

    /** App-detail minus: never below what is already used, never below 5m. */
    fun lowerLimit(a: AppCfg) { val floor = max(5, usedMin(a)); val eff = limitMin(a); if (eff - 5 >= floor) tune(a.pkg, -5) else if (eff > floor) tune(a.pkg, floor - eff) }
    fun raiseLimit(a: AppCfg) { if (remMin(a) > 0) tune(a.pkg, 5) }

    var history by mutableStateOf<UsageReader.History?>(null); private set
    private fun loadHistory() {
        val pkg = curPkg ?: return
        history = null
        viewModelScope.launch { history = withContext(kotlinx.coroutines.Dispatchers.Default) { runCatching { ot.usage.history(pkg) }.getOrNull() } }
    }

    fun setDark(d: Boolean) = store.update { it.copy(dark = d) }
    fun setAccent(k: String) = store.update { it.copy(accent = k) }
    fun setRemind(v: Boolean) = store.update { it.copy(remindOn = v) }
    fun setShield(v: Boolean) = store.update { it.copy(shieldOn = v) }
    fun setConfirmAll(v: Boolean) = store.update { it.copy(confirmAll = v) }

    // Debug-only helpers, the prototype's "Demo:" buttons.
    fun demoUse15() {
        val a = onApps().firstOrNull { remMin(it) > 0 } ?: return
        store.update { it.copy(debugUsedSec = it.debugUsedSec + (a.pkg to ((it.debugUsedSec[a.pkg] ?: 0) + 900))) }
        curPkg = a.pkg
        val r = remMin(a)
        viewModelScope.launch { delay(400); if (r <= 0) screen = Screen.locked else if (r <= 15 && a.remind) screen = Screen.warn }
    }
    fun demoWarn() { curPkg = onApps().firstOrNull()?.pkg; screen = Screen.warn }
    /** Debug only: `adb shell am start -n app.overtime/.MainActivity --es debug_screen lose` jumps to any screen. */
    fun debugShow(name: String) {
        val s = runCatching { Screen.valueOf(name) }.getOrNull() ?: return
        val pkg = state.value.apps.firstOrNull { it.on }?.pkg ?: return
        curPkg = pkg; playPkg = pkg
        result = HandResult(if (s == Screen.win) "win" else "lose", 28, pkg)
        go(s)
    }
    fun demoNewDay() { store.update { it.copy(dayKey = "", debugUsedSec = emptyMap()) }; ot.closeDayIfNeeded(); go(Screen.home) }

    // ---- account ------------------------------------------------------------------------------
    var emailMode by mutableStateOf(false)
    var email by mutableStateOf("")
    var code by mutableStateOf("")
    var codeSent by mutableStateOf(false); private set
    var handleInput by mutableStateOf("Moss")
    var authBusy by mutableStateOf(false); private set
    var authMsg by mutableStateOf<String?>(null); private set
    var signInOnly = false; private set

    fun beginSignIn() { signInOnly = true; email = ""; code = ""; codeSent = false; authMsg = null; emailMode = true; go(Screen.account) }
    fun beginCreate() { signInOnly = false; authMsg = null; go(Screen.account) }

    fun googleApple() { authMsg = "Google and Apple sign-in arrive with the store release. Use email for now." }

    fun createAccount() {
        authMsg = null
        val name = handleInput.trim()
        if (!emailMode) { authMsg = "Choose email to continue."; return }
        if (!Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(email.trim())) { authMsg = "Enter a valid email."; return }
        if (!signInOnly && name.length !in 2..14) { authMsg = "Display name needs 2 to 14 characters."; return }
        viewModelScope.launch {
            authBusy = true
            try {
                if (!codeSent) {
                    val r = api.authStart(email.trim())
                    codeSent = true
                    if (BuildConfig.DEBUG && r.devCode != null) code = r.devCode
                    authMsg = "We sent a 6 digit code to ${email.trim()}."
                } else {
                    val r = api.authVerify(email.trim(), code.trim(), name.ifEmpty { "Player" }, Day.tzOffsetMinutes())
                    store.update { it.copy(token = r.token, handle = r.user.displayName, email = email.trim()) }
                    me = r.user; mirrorMe(r.user)
                    runCatching { api.setCap(state.value.cap) }.getOrNull()?.let { me = it; mirrorMe(it) }
                    codeSent = false; code = ""
                    if (signInOnly) go(Screen.limit) else { playTab = "pool"; store.update { it.copy(introSeen = true) }; go(Screen.play) }
                    signInOnly = false
                }
            } catch (e: ApiError) { authMsg = e.message } catch (e: Exception) { authMsg = NO_NET }
            authBusy = false
        }
    }

    // ---- play ---------------------------------------------------------------------------------
    // Hands, cap, pause and history live on the phone, so solo play needs no network and no account.
    // The server is only used for the shared pool ("pool" mode), the focus board and friends.
    var playTab by mutableStateOf("overview")
    var model by mutableStateOf("app")
    var lb by mutableStateOf("all")
    var me by mutableStateOf<Me?>(null); private set
    var pool by mutableStateOf<Pool?>(null); private set
    var livePool by mutableStateOf<Long?>(null); private set
    var friends by mutableStateOf<Friends?>(null); private set
    var board by mutableStateOf(emptyList<BoardRow>()); private set
    var profile by mutableStateOf<Profile?>(null); private set
    var netMsg by mutableStateOf<String?>(null); private set
    var inviteLink by mutableStateOf<String?>(null); private set
    // Pools are per app. Playing in one is a deliberate act from the Pool tab: pick the app's pool, then play in it.
    var poolApp by mutableStateOf<String?>(null); private set      // the pool being looked at, null = the list
    var poolRows by mutableStateOf(emptyList<PoolRow>()); private set
    var playInPool by mutableStateOf(false); private set           // the hand being set up is a pool hand, not a solo one
    private var live: Job? = null
    private val engine = Blackjack.Engine()

    val signedIn get() = state.value.token != null

    /** Server data only ever adds to local state: a pause is never shortened, the local cap is never overwritten. */
    private fun mirrorMe(m: Me) = store.update { it.copy(handle = m.displayName, coolUntil = max(it.coolUntil, m.pausedUntil ?: 0)) }

    fun playable(): List<AppCfg> = onApps().filter { remMin(it) > 0 }
    val handsToday get() = max(state.value.hands, me?.handsToday ?: 0)
    val cap get() = state.value.cap
    val capped get() = cap > 0 && handsToday >= cap
    val pausedUntil get() = max(state.value.coolUntil, me?.pausedUntil ?: 0).takeIf { it > System.currentTimeMillis() }
    val canPlay get() = playable().isNotEmpty() && !capped && pausedUntil == null

    fun enterPlay() {
        resumeLocalHand()
        if (signedIn) { loadMe(); loadPlayTab(); resumeOpenPoolHand() }
    }

    fun selectPlayTab(t: String) { playTab = t; loadPlayTab() }

    private fun loadMe() = viewModelScope.launch {
        runCatching { api.me() }.onSuccess { me = it; mirrorMe(it); netMsg = null }.onFailure { netMsg = if (it is ApiError) it.message else NO_NET }
    }

    fun loadPlayTab() {
        if (!signedIn) return
        viewModelScope.launch {
            try {
                when (playTab) {
                    "pool" -> {
                        if (model == "app") {
                            poolRows = api.pools(onApps().map { it.pkg })
                            pool = poolApp?.let { api.pool(it) }
                        } else { pool = api.pool(null) }
                        board = api.board(lb)
                        startLive()
                    }
                    "friends" -> friends = api.friends()
                }
                netMsg = null
            } catch (e: ApiError) { netMsg = e.message } catch (e: Exception) { netMsg = NO_NET }
        }
    }

    fun setBoardScope(s: String) { lb = s; viewModelScope.launch { runCatching { api.board(s) }.onSuccess { board = it } } }
    fun chooseModel(m: String) { model = m; livePool = null; if (playTab == "pool") loadPlayTab() }
    fun openPool(pkg: String) { poolApp = pkg; pool = null; livePool = null; loadPlayTab() }
    fun closePool() { poolApp = null; pool = null; livePool = null; live?.cancel(); live = null; loadPlayTab() }

    /** Live balance for what is on screen: one app's pool, or the phone-time pool. Restarted whenever the selection changes. */
    private fun startLive() {
        val app = if (model == "app") poolApp else null
        if (live?.isActive == true && liveKey == app) return
        live?.cancel(); liveKey = app
        if (model == "app" && app == null) return // the list has no live number
        live = viewModelScope.launch {
            while (true) {
                runCatching { api.poolLive(app) { t -> livePool = if (model == "app") t.inApp.pool else t.phone.pool; viewModelScope.launch { runCatching { pool = api.pool(app) } } } }
                delay(3000)
            }
        }
    }
    private var liveKey: String? = null

    fun poolValue(): Long = (if (model == "app") pool?.inApp?.pool else pool?.phone?.pool) ?: 0

    fun follow(f: Friend) = viewModelScope.launch { runCatching { api.follow(f.userId); friends = api.friends(); if (screen == Screen.friend) profile = api.profile(f.userId) } }
    fun toggleFollow(p: Profile) = viewModelScope.launch {
        runCatching { if (p.following) api.unfollow(p.userId) else api.follow(p.userId); profile = api.profile(p.userId); friends = api.friends() }
    }
    fun openFriend(userId: String) { profile = null; go(Screen.friend); viewModelScope.launch { profile = runCatching { api.profile(userId) }.getOrNull() } }
    fun invite() = viewModelScope.launch { inviteLink = runCatching { api.invite().link }.getOrNull() }

    // pause and cap: decided here, pushed to the server (best effort) so pool hands follow the same rules
    var cooling by mutableStateOf<String?>(null); private set

    fun pause(label: String) {
        val (code, ms) = mapOf("24 hours" to ("24h" to 86_400_000L), "7 days" to ("7d" to 7 * 86_400_000L), "30 days" to ("30d" to 30 * 86_400_000L))[label] ?: return
        store.update { it.copy(coolUntil = max(System.currentTimeMillis() + ms, it.coolUntil), coolLabel = label) } // never shorter than an existing pause
        cooling = label
        if (signedIn) viewModelScope.launch { runCatching { api.pause(code) }.onSuccess { me = it; mirrorMe(it) } }
    }

    private fun capText(c: Int) = if (c > 0) "$c per day" else "No limit"
    private fun capShort(c: Int) = if (c > 0) "$c" else "no cap"
    val capLabel get() = state.value.capNext?.let { "${capShort(state.value.cap)} now, ${capShort(it)} tomorrow" } ?: capText(state.value.cap)

    fun cycleCap() {
        val s = state.value
        val target = mapOf(1 to 3, 3 to 5, 5 to 0, 0 to 1)[s.capNext ?: s.cap] ?: 3
        fun rank(c: Int) = if (c == 0) Int.MAX_VALUE else c
        // lowering applies now; raising waits for the next 06:00, same rule the server uses
        if (rank(target) <= rank(s.cap)) store.update { it.copy(cap = target, capNext = null) } else store.update { it.copy(capNext = target) }
        if (signedIn) viewModelScope.launch { runCatching { api.setCap(target) }.onSuccess { me = it } }
    }

    // hand
    var playPkg by mutableStateOf<String?>(null); private set
    var pct by mutableStateOf(1f); private set
    var armed by mutableStateOf(false); private set
    var hand by mutableStateOf<Hand?>(null); private set
    var dealerShown by mutableStateOf(0); private set
    var busy by mutableStateOf(false); private set
    var playMsg by mutableStateOf<String?>(null); private set
    var result by mutableStateOf<HandResult?>(null); private set

    fun currentPlay(): AppCfg? = playable().firstOrNull { it.pkg == playPkg } ?: playable().firstOrNull() ?: cfg(playPkg)
    fun stakeNow(): Int = currentPlay()?.let { max(1, (remMin(it) * pct).roundToInt()) } ?: 0

    /** Solo: pick any app with time left, play on the phone. */
    fun goBet() { if (!canPlay) return; pct = 1f; armed = false; playMsg = null; hand = null; playInPool = false; screen = Screen.bet }

    /** Pool: only reachable from an app's pool page. The hand is dealt by the server and settles against that pool. */
    fun goBetPool(pkg: String) {
        if (!signedIn || !canPlay || playable().none { it.pkg == pkg }) return
        playPkg = pkg; pct = 1f; armed = false; playMsg = null; hand = null; playInPool = true; screen = Screen.bet
    }

    fun pickPlayApp(pkg: String) { playPkg = pkg; armed = false }
    fun choosePct(p: Float) { pct = p; armed = false }

    fun deal() {
        val a = currentPlay() ?: return
        if (remMin(a) <= 0 || busy) return
        if (pct == 1f && state.value.confirmAll && !armed) { armed = true; return }
        playMsg = null; armed = false; playPkg = a.pkg
        if (playInPool && signedIn) dealPool(a) else dealLocal(a)
    }

    // -- solo: dealt, played and settled on the phone
    private fun viewOf(l: LocalHand, outcome: String?): Hand {
        val settled = outcome != null
        return Hand(
            id = LOCAL, appId = l.appId, stake = l.stake, state = if (settled) "settled" else "player_turn",
            player = l.player, dealer = if (settled) l.dealer else listOf(l.dealer[0], Card("?", "")),
            playerTotal = Blackjack.total(l.player), dealerTotal = if (settled) Blackjack.total(l.dealer) else null,
            outcome = outcome, delta = when (outcome) { "win" -> l.stake; "lose" -> -l.stake; null -> null; else -> 0 },
            handsToday = state.value.hands,
        )
    }

    private fun dealLocal(a: AppCfg) {
        val r = engine.deal()
        val l = LocalHand(a.pkg, stakeNow(), r.player, r.dealer, System.currentTimeMillis())
        store.update { it.copy(hands = it.hands + 1) }
        if (r.outcome != null) { settleLocal(l, r.outcome); return }
        store.update { it.copy(localHand = l) }
        hand = viewOf(l, null); dealerShown = 2; screen = Screen.hand
    }

    private fun localHit() {
        val l = state.value.localHand ?: return
        val r = engine.hit(Blackjack.Round(l.player, l.dealer))
        val n = l.copy(player = r.player)
        if (r.outcome != null) settleLocal(n, r.outcome) else { store.update { it.copy(localHand = n) }; hand = viewOf(n, null) }
    }

    private fun localStand() {
        val l = state.value.localHand ?: return
        val r = engine.stand(Blackjack.Round(l.player, l.dealer))
        settleLocal(l.copy(dealer = r.dealer), r.outcome ?: "lose")
    }

    /** Limit and history change at once, so closing the app during the animation can't undo a loss. */
    private fun settleLocal(l: LocalHand, outcome: String) {
        val h = viewOf(l, outcome)
        applyOutcome(h)
        store.update { it.copy(localHand = null) }
        hand = h; dealerShown = if (h.playerTotal > 21) h.dealer.size else 2; screen = Screen.hand
        busy = true
        viewModelScope.launch { reveal(h, applied = true); busy = false }
    }

    private fun resumeLocalHand() {
        val l = state.value.localHand ?: return
        if (hand != null) return
        if (System.currentTimeMillis() - l.startedAt > ABANDON_MS) { abandonLocal(l); return }
        playPkg = l.appId; hand = viewOf(l, null); dealerShown = 2; screen = Screen.hand
    }

    /** A hand left open for 15 minutes counts as lost; there is no walking away from a bad one. */
    private fun abandonLocal(l: LocalHand) {
        applyOutcome(viewOf(l, "lose"))
        store.update { it.copy(localHand = null) }
    }

    // -- pool: dealt and settled by the server
    private fun dealPool(a: AppCfg) {
        busy = true
        viewModelScope.launch {
            try {
                val h = api.deal(a.pkg, remMin(a), stakeNow())
                store.update { it.copy(hands = max(it.hands, h.handsToday)) }
                showHand(h)
            } catch (e: ApiError) { playMsg = e.message; loadMe() } catch (e: Exception) { playMsg = "Can't reach the pool right now. Play solo instead, it works offline." }
            busy = false
        }
    }

    private fun resumeOpenPoolHand() {
        if (hand != null) return
        viewModelScope.launch { runCatching { api.openHand() }.getOrNull()?.takeIf { it.state == "player_turn" }?.let { playPkg = it.appId; showHand(it) } }
    }

    private suspend fun showHand(h: Hand) {
        hand = h; dealerShown = h.dealer.size; screen = Screen.hand
        if (h.state == "settled") reveal(h)
    }

    fun hit() { val h = hand ?: return; if (h.id == LOCAL) { if (!busy) localHit() } else act { api.hit(it) } }
    fun stand() { val h = hand ?: return; if (h.id == LOCAL) { if (!busy) localStand() } else act { api.stand(it) } }

    private fun act(call: suspend (String) -> Hand) {
        val h = hand ?: return
        if (busy || h.state != "player_turn") return
        busy = true
        viewModelScope.launch {
            try {
                val n = call(h.id)
                hand = n
                if (n.state == "settled") reveal(n)
            } catch (e: ApiError) { playMsg = e.message } catch (e: Exception) { playMsg = NO_NET }
            busy = false
        }
    }

    /** Dealer's cards turn over one by one (already dealt), then the result screen. `applied`: the outcome is already in the store. */
    private suspend fun reveal(h: Hand, applied: Boolean = false) {
        val first = if (h.player.size >= 2 && h.playerTotal > 21) h.dealer.size else 2 // bust: dealer never plays
        dealerShown = first
        delay(600)
        while (dealerShown < h.dealer.size) { delay(750); dealerShown += 1 }
        delay(if (h.playerTotal > 21) 700 else 800)
        if (!applied) applyOutcome(h)
        showResult(h)
        if (signedIn) loadMe()
    }

    private fun applyOutcome(h: Hand) {
        val name = cfg(h.appId)?.name ?: ""
        val row = when (h.outcome) {
            "win" -> HandRow("Bonus ${fmtMin(h.stake)} on $name", "+${fmtMin(h.stake)}", h.stake)
            "lose" -> HandRow("Spent ${fmtMin(h.stake)} on $name", "-${fmtMin(h.stake)}", -h.stake)
            else -> HandRow("Push on $name, kept ${fmtMin(h.stake)}", "0m", 0)
        }
        store.update { it.copy(adjust = it.adjust + (h.appId to ((it.adjust[h.appId] ?: 0) + (h.delta ?: 0))), history = listOf(row) + it.history) }
    }

    private fun showResult(h: Hand) {
        result = HandResult(h.outcome ?: "push", h.stake, h.appId)
        hand = null
        screen = when (h.outcome) { "win" -> Screen.win; "lose" -> Screen.lose; else -> Screen.play }
    }

    companion object {
        const val LOCAL = "local"
        const val ABANDON_MS = 15 * 60_000L
        const val NO_NET = "Can't reach Overtime right now. Check your connection and try again." }
}
