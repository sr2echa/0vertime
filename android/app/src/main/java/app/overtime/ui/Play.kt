package app.overtime.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overtime.core.Blackjack
import app.overtime.core.fmtMin
import app.overtime.core.signedMin
import app.overtime.data.BoardRow
import app.overtime.data.Card as PlayingCard
import app.overtime.data.Catalog
import app.overtime.data.Friend
import app.overtime.data.State
import kotlin.math.abs
import kotlin.math.max

private val CardRed = Color(0xFFB8483A)
private val CardInk = Color(0xFF1A1612)
private val FeltText = Color(0xFFECE9DE)

// ---- intro and account ------------------------------------------------------------------------

@Composable
fun PlayIntroScreen(vm: AppViewModel) = Page(
    padBottom = 24,
    top = {
        Txt("Play", serif(28, -.015f), T.ink)
        Box(Modifier.fillMaxWidth().height(96.dp).padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(96.dp).clip(CircleShape).background(Brush.radialGradient(listOf(T.f1, T.f3))).border(1.dp, T.line2, CircleShape))
            FanCard("K", "♥︎", CardRed, -12f, Modifier.offset(x = (-28).dp, y = (-6).dp))
            FanCard("A", "♠︎", CardInk, 8f, Modifier.offset(x = 24.dp, y = (-10).dp))
        }
        H1("Play with the time left on an app.", size = 32)
        Body("Optional and separate from your limits. Win a hand and that app's time doubles. Lose and it is spent for the day.", Modifier.padding(top = 0.dp), size = 14)
        Card(Modifier.padding(top = 12.dp).fillMaxWidth(), PaddingValues(horizontal = 14.dp, vertical = 13.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                listOf(
                    Ph.coins to "Minutes only. No money, no cash value.",
                    Ph.warning to "Spend all of an app's time and it locks until morning.",
                    Ph.shieldCheck to "Calls, maps and essentials never lock.",
                    Ph.handPalm to "Pause play any time, right on the Play page.",
                ).forEach { (i, t) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Ic(i, 18, T.accT); Txt(t, sans(13, 400, 1.35f), T.ink2) }
                }
            }
        }
        Txt("Hands are played on this phone and need no account or network. A free account is only for the shared pool, friends and the focus board.", sans(12, 400, 1.4f), T.mute2, Modifier.padding(top = 10.dp))
    },
    bottom = {
        Btn("Start playing", vm::startPlaying)
        GhostBtn("Join the pool with a free account", vm::beginCreate)
    },
)

@Composable
private fun FanCard(rank: String, suit: String, color: Color, rot: Float, modifier: Modifier) =
    Column(
        modifier.rotate(rot).shadow(12.dp, RoundedCornerShape(12.dp)).size(54.dp, 76.dp).clip(RoundedCornerShape(12.dp)).background(T.paper).padding(8.dp),
    ) { Txt(rank, serif(20, 0f, 1f), color); Txt(suit, sans(12), color) }

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String, serifStyle: Boolean, keyboard: KeyboardType = KeyboardType.Text, max: Int = 60, borderAccent: Boolean = true) {
    val style = if (serifStyle) serif(27) else sans(18, 500)
    BasicTextField(
        value, { if (it.length <= max) onChange(it) },
        Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(20.dp)).background(T.s1).border(2.dp, if (borderAccent) T.acc else T.line2, RoundedCornerShape(20.dp)),
        textStyle = style.copy(color = T.ink), singleLine = true, cursorBrush = SolidColor(T.acc),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        decorationBox = { inner ->
            Box(Modifier.padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Txt(hint, style, T.mute3)
                inner()
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountScreen(vm: AppViewModel) = Page(
    bottom = {
        vm.authMsg?.let { Txt(it, sans(13, 500, 1.4f), if (it.startsWith("We sent")) T.accT else T.neg, Modifier.padding(bottom = 12.dp)) }
        Btn(
            if (vm.authBusy) "One moment" else if (vm.codeSent) (if (vm.signInOnly) "Verify and sign in" else "Verify and create account") else if (vm.signInOnly) "Send code" else "Create account",
            vm::createAccount, enabled = !vm.authBusy,
        )
    },
    top = {
        BackRow("Back", Ph.arrowLeft) { vm.back() }
        H1(if (vm.signInOnly) "Welcome\nback." else "Create your\naccount.", Modifier.padding(top = 10.dp))
        Body("Used for your results, the pool and friends. Nothing changes for your app limits.")
        Column(Modifier.padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth().height(58.dp).press(vm::googleApple).clip(CircleShape).background(T.s2).border(1.dp, T.line2, CircleShape),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) { Ic(Ph.google, 20, T.ink); Txt("  Continue with Google", sans(16, 600), T.ink) }
            if (!vm.emailMode) Row(
                Modifier.fillMaxWidth().height(58.dp).press({ vm.emailMode = true }).clip(CircleShape).background(T.s2).border(1.dp, T.line2, CircleShape),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) { Ic(Ph.envelope, 20, T.ink); Txt("  Continue with email", sans(16, 600), T.ink) }
            else Field(vm.email, { vm.email = it }, "you@example.com", false, KeyboardType.Email, borderAccent = false)
            if (vm.codeSent) Field(vm.code, { vm.code = it.filter(Char::isDigit) }, "6 digit code", false, KeyboardType.NumberPassword, 6)
        }
        if (!vm.signInOnly) {
            Txt("Display name", sans(13, 600), T.mute2, Modifier.padding(top = 24.dp))
            Box(Modifier.padding(top = 8.dp)) { Field(vm.handleInput, { vm.handleInput = it }, "Moss", true, max = 14) }
            Txt("Shown to friends and on the pool board. A nickname works best.", sans(13), T.mute2, Modifier.padding(top = 8.dp))
            FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Moss", "Quiet Fox", "Early Bird", "Slow Tea", "Dusk").forEach { n -> Pill(n, vm.handleInput == n, { vm.handleInput = n }) }
            }
        }
    },
)

// ---- hub --------------------------------------------------------------------------------------

private fun weekSaved(s: State, todayRem: Int): List<Int> {
    val keys = s.stats.keys.sorted().takeLast(6)
    val past = keys.map { s.stats[it]!!.saved }
    return List(6 - past.size) { 0 } + past + todayRem
}

@Composable
fun PlayHubScreen(vm: AppViewModel) {
    val s = vm.state.collectAsStateValue()
    val line3 = T.line3
    Page(padTop = 6, padBottom = 22) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Txt("Play", serif(34, -.015f), T.ink); ProfileButton(vm, Screen.play)
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp).drawBehind { drawLine(line3, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            listOf("overview" to "Overview", "pool" to "Pool", "friends" to "Friends").forEach { (k, l) ->
                val on = vm.playTab == k
                Column(Modifier.height(42.dp).width(androidx.compose.foundation.layout.IntrinsicSize.Max).press({ vm.selectPlayTab(k) }, scale = .97f), verticalArrangement = Arrangement.Bottom) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Txt(l, serif(19), if (on) T.ink else T.mute2) }
                    Box(Modifier.fillMaxWidth().height(2.dp).background(if (on) T.acc else Color.Transparent))
                }
            }
        }
        if (vm.signedIn && vm.playTab != "overview") vm.netMsg?.let { Txt("$it Solo play still works.", sans(13, 500, 1.4f), T.neg, Modifier.padding(top = 14.dp).press({ vm.enterPlay() }, scale = .99f)) }
        when (vm.playTab) {
            "overview" -> OverviewTab(vm, s)
            "pool" -> PoolTab(vm)
            else -> FriendsTab(vm)
        }
    }
}

private fun reopens(until: Long): String {
    val m = ((until - System.currentTimeMillis()) / 60000).coerceAtLeast(1)
    return if (m >= 1440) "${m / 1440}d ${m % 1440 / 60}h" else "${m / 60}h ${m % 60}m"
}

@Composable
private fun OverviewTab(vm: AppViewModel, s: State) {
    val paused = vm.pausedUntil
    val on = vm.onApps()
    val todayRem = on.sumOf { vm.remMin(it) }
    val days = weekSaved(s, todayRem)
    val net = s.stats.entries.sortedBy { it.key }.takeLast(6).sumOf { it.value.net } + s.history.sumOf { it.n }
    val (title, sub) = when {
        paused != null -> "Play paused" to "Reopens in ${reopens(paused)}"
        vm.capped -> "Out of hands today" to "Back tomorrow"
        vm.playable().isEmpty() -> "Nothing to play with" to "Every app is at its limit"
        else -> "Play a hand" to "Choose an app with time left"
    }
    Row(
        Modifier.padding(top = 20.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).border(1.dp, if (paused != null) T.acc else T.line2, RoundedCornerShape(24.dp)).padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Ic(Ph.handPalm, 24, T.accT)
        Column(Modifier.weight(1f)) {
            Txt(if (paused != null) "Play is paused" else "Pause play", serif(21), T.ink)
            Txt(if (paused != null) "Reopens in ${reopens(paused)}. Your app limits keep working." else "Take a break any time. Your app limits keep working.", sans(13, 400, 1.4f), T.mute, Modifier.padding(top = 2.dp))
        }
        Box(Modifier.height(38.dp).press({ vm.go(Screen.cooloff) }).clip(CircleShape).background(T.acc).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Txt(if (paused != null) "Manage" else "Pause", sans(13, 600), T.onAcc)
        }
    }
    val can = vm.canPlay
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().height(68.dp).press({ vm.goBet() }, can).clip(CircleShape).background(if (can) T.acc else T.s2).padding(horizontal = 28.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(title, serif(23), if (can) T.onAcc else T.mute2)
            Txt(sub, sans(12.5f, 500), if (can) T.onAcc else T.mute2, Modifier.alpha(.8f))
        }
        Ic(Ph.arrowRight, 20, if (can) T.onAcc else T.mute2)
    }
    Row(Modifier.padding(top = 30.dp).fillMaxWidth()) {
        Column(Modifier.weight(1f)) { Txt("Saved this week", sans(13), T.mute2); Txt(fmtMin(days.sum()), serif(42, 0f, 1.1f), T.ink, Modifier.padding(top = 4.dp)) }
        Column(Modifier.weight(1f)) {
            Txt("Net from hands", sans(13), T.mute2)
            Txt(if (net == 0) "0m" else signedMin(net), serif(42, 0f, 1.1f), if (net > 0) T.accT else if (net < 0) T.neg else T.mute, Modifier.padding(top = 4.dp))
        }
    }
    Txt("Minutes saved per day", sans(13), T.mute2, Modifier.padding(top = 28.dp, bottom = 10.dp))
    Bars(days, dayLetters(), 80, 20, max(days.max(), 1))
    Row(Modifier.padding(top = 28.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Txt("Hands today", serif(20), T.ink)
        Txt(if (vm.cap > 0) "${vm.handsToday} of ${vm.cap}" else "${vm.handsToday}", sans(13, 500), T.mute2, Modifier.padding(bottom = 2.dp))
    }
    if (s.history.isEmpty()) Txt("No hands yet today.", sans(15, 400, 1.5f), T.mute2, Modifier.padding(vertical = 10.dp))
    s.history.take(6).forEach { h ->
        HLine()
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Txt(h.text, sans(15), T.ink2, Modifier.weight(1f)); Txt(h.value, mono(15, 500), if (h.n > 0) T.accT else if (h.n < 0) T.neg else T.mute)
        }
    }
}

private fun dayLetters(): List<String> {
    val l = "SMTWTFS"
    return List(7) { i -> l[java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, i - 6) }.get(java.util.Calendar.DAY_OF_WEEK) - 1].toString() }
}

@Composable
private fun JoinCard(vm: AppViewModel, text: String) =
    Card(Modifier.padding(top = 22.dp).fillMaxWidth(), PaddingValues(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Txt("Join the pool", serif(23), T.ink)
            Txt(text, sans(14, 400, 1.45f), T.mute)
            Btn("Create free account", vm::beginCreate, height = 50)
            Txt("Solo hands on this phone need no account.", sans(12), T.mute2)
        }
    }

@Composable
private fun PoolTab(vm: AppViewModel) {
    if (!vm.signedIn) {
        JoinCard(vm, "Every limited app has its own pool. Minutes spent on a hand go into that app's pool and bonuses come out of it. A free account lets you pick a pool, play in it and see the focus board.")
        return
    }
    val app = vm.model == "app"
    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Pill("App pools", app, { vm.chooseModel("app") }); Pill("All phone time", !app, { vm.chooseModel("phone") })
    }
    if (app && vm.poolApp == null) PoolList(vm) else PoolDetail(vm)
    Row(Modifier.fillMaxWidth().padding(top = 32.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Txt("Focus board", serif(20), T.ink)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill("Everyone", vm.lb == "all", { vm.setBoardScope("all") }, small = true); Pill("Friends", vm.lb == "friends", { vm.setBoardScope("friends") }, small = true)
        }
    }
    vm.board.forEachIndexed { i, r -> BoardLine(i, r) }
}

/** One pool per limited app. Nothing is played here; pick a pool to see it and play in it. */
@Composable
private fun PoolList(vm: AppViewModel) {
    val apps = vm.onApps()
    Txt("Choose a pool", serif(20), T.ink, Modifier.padding(top = 26.dp))
    Txt("Each limited app has its own pool. A hand only counts here when you play it from that app's pool; hands from Overview stay on your phone.", sans(14.5f, 400, 1.5f), T.mute, Modifier.padding(top = 6.dp, bottom = 8.dp))
    if (apps.isEmpty()) Txt("No apps are limited today.", sans(15), T.mute2, Modifier.padding(vertical = 10.dp))
    apps.forEach { a ->
        val bal = vm.poolRows.firstOrNull { it.appId == a.pkg }?.pool
        Column(Modifier.fillMaxWidth().press({ vm.openPool(a.pkg) }, scale = .985f)) {
            HLine()
            Row(Modifier.padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AppTile(a.pkg, Catalog.initialsOf(a.name), 44)
                Column(Modifier.weight(1f)) {
                    Txt(a.name, serif(21), T.ink, maxLines = 1)
                    Txt(if (bal != null) "%,dm in the pool".format(bal) else "Loading", sans(13), T.mute2, Modifier.padding(top = 1.dp))
                }
                Ic(Ph.caretRight, 20, T.mute2)
            }
        }
    }
}

@Composable
private fun PoolDetail(vm: AppViewModel) {
    val p = vm.pool
    val app = vm.model == "app"
    val cfg = vm.cfg(vm.poolApp)
    val name = cfg?.name ?: "App"
    if (app) {
        BackRow("Pools", Ph.caretLeft) { vm.closePool() }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppTile(cfg?.pkg, Catalog.initialsOf(name), 44); Txt(name, serif(30, -.015f), T.ink, maxLines = 1)
        }
    }
    Txt(if (app) "${name.uppercase()} POOL" else "ALL PHONE TIME POOL", sans(13), T.mute2, Modifier.padding(top = if (app) 22.dp else 26.dp))
    Txt("%,d".format(vm.livePool ?: vm.poolValue()) + "m", serif(76, -.02f, 1.05f), T.ink, Modifier.padding(top = 2.dp))
    Txt(
        if (app) "Minutes spent on $name hands go into this pool and bonuses are paid out of it. When the pool runs low, hands are paused."
        else "Everyone who ends the day under their limits adds their leftover minutes. The pool grows when people put the phone down.",
        sans(14.5f, 400, 1.5f), T.mute, Modifier.padding(top = 10.dp),
    )
    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(34.dp)) {
        val a = if (app) "Spent today" to "%,dm".format(p?.inApp?.spentToday ?: 0) else "Saved today" to "%,dm".format(p?.phone?.savedToday ?: 0)
        val b = if (app) "Paid out" to "%,dm".format(p?.inApp?.paidOutToday ?: 0) else "Under limits" to "${p?.phone?.underLimitsPct ?: 0}%"
        Column { Txt(a.first, sans(13), T.mute2); Txt(a.second, mono(17, 600), T.ink, Modifier.padding(top = 4.dp)) }
        Column { Txt(b.first, sans(13), T.mute2); Txt(b.second, mono(17, 600), T.accT, Modifier.padding(top = 4.dp)) }
    }
    if (app && cfg != null) {
        val why = when {
            vm.pausedUntil != null -> "Play is paused."
            vm.capped -> "You're out of hands for today."
            vm.remMin(cfg) <= 0 -> "$name has no time left to play with."
            else -> null
        }
        Btn("Play in the $name pool", { vm.goBetPool(cfg.pkg) }, Modifier.padding(top = 22.dp), enabled = why == null)
        Txt(why ?: "Your hand is dealt by the server and settles against this pool.", sans(12), if (why != null) T.neg else T.mute2, Modifier.fillMaxWidth().padding(top = 8.dp), TextAlign.Center)
    }
}

@Composable
private fun BoardLine(i: Int, r: BoardRow) {
    val line3 = T.line3
    val m = if (r.isMe) Modifier.padding(vertical = 2.dp).clip(RoundedCornerShape(18.dp)).background(T.s2).border(1.dp, T.line2, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp)
    else Modifier.drawBehind { drawLine(line3, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }
    Row(Modifier.fillMaxWidth().height(54.dp).then(m), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Txt("${r.rank}", serif(20), if (r.rank <= 3) T.accT else T.mute2, Modifier.width(24.dp))
        Txt(r.name, serif(19), T.ink, Modifier.weight(1f), maxLines = 1)
        Txt("${fmtMin(r.savedWeek)} saved", mono(13, 500), if (r.isMe) T.ink else T.accT)
    }
}

@Composable
private fun Avatar(initial: String, size: Int = 46, font: Int = 24) =
    Box(Modifier.size(size.dp).clip(CircleShape).background(T.s1).border(1.dp, T.line2, CircleShape), contentAlignment = Alignment.Center) { Txt(initial, serif(font), T.accT) }

@Composable
private fun FriendsTab(vm: AppViewModel) {
    if (!vm.signedIn) {
        JoinCard(vm, "Follow friends to see their saved minutes and their net from hands. Needs a free account.")
        return
    }
    val f = vm.friends
    val clip = LocalClipboardManager.current
    Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Txt("Following", serif(20), T.ink)
        Row(
            Modifier.height(36.dp).press({ vm.invite() }).clip(CircleShape).border(1.dp, T.line2, CircleShape).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) { Ic(Ph.userPlus, 16, T.ink); Txt(if (vm.inviteLink != null) "Link copied" else "Invite", sans(13, 600), T.ink) }
    }
    LaunchedEffect(vm.inviteLink) { vm.inviteLink?.let { clip.setText(AnnotatedString(it)) } }
    if (f != null && f.following.isEmpty()) Txt("You are not following anyone yet.", sans(15, 400, 1.5f), T.mute2, Modifier.padding(vertical = 10.dp))
    f?.following?.forEach { fr ->
        Column(Modifier.fillMaxWidth().press({ vm.openFriend(fr.userId) }, scale = .985f)) {
            HLine()
            Row(Modifier.padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Avatar(fr.name.take(1))
                Column(Modifier.weight(1f)) { Txt(fr.name, serif(21), T.ink); Txt("Saved ${fmtMin(fr.savedWeek)} this week", sans(13), T.mute2, Modifier.padding(top = 1.dp)) }
                Column(horizontalAlignment = Alignment.End) {
                    Txt(netText(fr.netWeek), mono(14, 600), netColor(fr.netWeek)); Txt("from hands", sans(11), T.mute2, Modifier.padding(top = 2.dp))
                }
            }
        }
    }
    Txt("Suggested", serif(20), T.ink, Modifier.padding(top = 28.dp, bottom = 6.dp))
    f?.suggested?.forEach { fr ->
        HLine()
        Row(Modifier.fillMaxWidth().padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Avatar(fr.name.take(1))
            Column(Modifier.weight(1f)) { Txt(fr.name, serif(21), T.ink); Txt("Saved ${fmtMin(fr.savedWeek)} this week", sans(13), T.mute2) }
            Box(Modifier.height(36.dp).press({ vm.follow(fr) }).clip(CircleShape).background(T.acc).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Txt("Follow", sans(13, 600), T.onAcc) }
        }
    }
    Txt("Friends see your saved minutes and your net from hands. Nothing else.", sans(13, 400, 1.4f), T.mute2, Modifier.padding(top = 14.dp))
}

private fun netText(n: Int) = if (n == 0) "0m" else signedMin(n)
@Composable private fun netColor(n: Int) = if (n > 0) T.accT else if (n < 0) T.neg else T.mute

@Composable
fun FriendScreen(vm: AppViewModel) {
    val p = vm.profile
    Page(padH = 22, padTop = 2, padBottom = 24) {
        BackRow("Friends", Ph.caretLeft) { vm.back() }
        if (p == null) { Txt("Loading.", sans(15), T.mute2, Modifier.padding(top = 20.dp)); return@Page }
        Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Avatar(p.name.take(1), 64, 30)
            Column(Modifier.weight(1f)) { Txt(p.name, serif(34), T.ink, maxLines = 1); Txt(if (p.following) "Following" else "Not following", sans(14), T.mute2) }
            Box(
                Modifier.height(38.dp).press({ vm.toggleFollow(p) }).clip(CircleShape).let { if (p.following) it.background(T.s2).border(1.dp, T.line2, CircleShape) else it.background(T.acc) }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Txt(if (p.following) "Following" else "Follow", sans(13, 600), if (p.following) T.ink else T.onAcc) }
        }
        Row(Modifier.padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(T.acc).padding(16.dp)) {
                Txt("Saved this week", sans(13, 600), T.onAcc); Txt(fmtMin(p.savedWeek), serif(36), T.onAcc, Modifier.padding(top = 4.dp))
            }
            Card(Modifier.weight(1f)) { Column { Txt("Net from hands", sans(13, 600), T.mute2); Txt(netText(p.netWeek), serif(36), netColor(p.netWeek), Modifier.padding(top = 4.dp)) } }
        }
        Card(Modifier.padding(top = 10.dp).fillMaxWidth(), PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp)) {
            Column { Txt("Minutes saved per day", sans(14, 500), T.ink, Modifier.padding(bottom = 12.dp)); Bars(p.days, dayLetters(), 80, 20, max(p.days.maxOrNull() ?: 1, 1)) }
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Card(Modifier.weight(1f)) { Column { Txt("Under limits", sans(13), T.mute2); Txt("${p.underLimitsDays} of 7 days", mono(18, 600), T.ink, Modifier.padding(top = 6.dp)) } }
            Card(Modifier.weight(1f)) { Column { Txt("Hand record", sans(13), T.mute2); Txt("${p.record.w}W ${p.record.l}L", mono(18, 600), T.ink, Modifier.padding(top = 6.dp)) } }
        }
    }
}

// ---- the hand ---------------------------------------------------------------------------------

private fun feltBrush() = Brush.radialGradient(listOf(Color(0xFF2B5444), Color(0xFF1D3D31), Color(0xFF112A21)), center = Offset(500f, 300f), radius = 1200f)

@Composable
fun BetScreen(vm: AppViewModel) {
    val pa = vm.currentPlay()
    vm.state.collectAsStateValue()
    val stake = vm.stakeNow()
    val rem = pa?.let { vm.remMin(it) } ?: 0
    Page(padH = 16, padTop = 2, padBottom = 16, bottom = {
        val label = if (vm.armed) "Tap again to confirm" else if (vm.pct == 1f) "Commit all, ${fmtMin(stake)}" else "Commit ${fmtMin(stake)} and deal"
        vm.playMsg?.let { Txt(it, sans(13, 500, 1.4f), T.neg, Modifier.padding(top = 10.dp, start = 8.dp)) }
        Btn(label, vm::deal, Modifier.padding(top = 12.dp), height = 62, enabled = !vm.busy && pa != null, bg = if (vm.armed) T.paper else null)
        Txt("Minutes only. No money involved.", sans(12), T.mute2, Modifier.fillMaxWidth().padding(top = 10.dp), TextAlign.Center)
    }) {
        Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(Modifier.size(44.dp).press({ vm.back() }, scale = .92f), contentAlignment = Alignment.Center) { Ic(Ph.arrowLeft, 22, T.ink) }
            Txt("Play a hand", serif(23), T.ink)
        }
        if (vm.playInPool) {
            Row(Modifier.padding(start = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppTile(pa?.pkg, Catalog.initialsOf(pa?.name ?: ""), 36)
                Column {
                    Txt("${pa?.name ?: ""} pool", serif(21), T.ink, maxLines = 1)
                    Txt("Minutes go to and come from this pool.", sans(12), T.mute2)
                }
            }
        } else {
            Txt("Play with", sans(13, 500), T.mute2, Modifier.padding(start = 8.dp, top = 6.dp, bottom = 8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp).padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                vm.playable().forEach { a ->
                    val on = a.pkg == pa?.pkg
                    Row(
                        Modifier.press({ vm.pickPlayApp(a.pkg) }).clip(RoundedCornerShape(20.dp)).let { if (on) it.background(T.acc) else it.background(T.s2).border(1.dp, T.line2, RoundedCornerShape(20.dp)) }.padding(start = 10.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AppTile(a.pkg, Catalog.initialsOf(a.name), 30)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Txt(a.name, sans(14, 600), if (on) T.onAcc else T.ink, maxLines = 1)
                            Txt(fmtMin(vm.remMin(a)), mono(12, 500), if (on) T.onAcc else T.ink, Modifier.alpha(.85f))
                        }
                    }
                }
            }
            Txt("Plays on this phone. No account, no network.", sans(12), T.mute2, Modifier.padding(start = 8.dp, top = 8.dp))
        }
        Column(
            Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(feltBrush()).border(1.dp, T.line2, RoundedCornerShape(30.dp)).padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Txt("Minutes to commit", sans(13, 500), T.gold)
            val coins = (vm.pct * 7).let { kotlin.math.round(it).toInt() }.coerceIn(1, 7)
            Box(Modifier.padding(top = 10.dp, bottom = 4.dp).fillMaxWidth().height(124.dp), contentAlignment = Alignment.BottomCenter) {
                val step = if (coins > 1) minOf(12f, 38f / (coins - 1)) else 0f // keep the stack inside its 124dp slot
                repeat(coins) { i -> Coin(i, step) }
            }
            Txt(fmtMin(stake), serif(58, 0f, 1f), FeltText)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.clip(CircleShape).background(T.gold).padding(horizontal = 14.dp, vertical = 8.dp)) { Txt("Becomes ${fmtMin(stake * 2)}", mono(14, 700), Color(0xFF17190F)) }
                Box(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = .3f)).border(1.dp, Color.White.copy(alpha = .18f), CircleShape).padding(horizontal = 14.dp, vertical = 8.dp)) { Txt("Lose ${fmtMin(stake)}", mono(14, 700), Color(0xFFF0B9AA)) }
            }
        }
        Row(Modifier.padding(top = 12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(.25f to "¼", .5f to "½", 1f to "ALL").forEach { (p, l) ->
                val on = vm.pct == p
                Column(
                    Modifier.weight(1f).height(74.dp).press({ vm.choosePct(p) }).clip(RoundedCornerShape(26.dp)).let { if (on) it.background(T.acc) else it.background(T.s2).border(1.dp, T.line2, RoundedCornerShape(26.dp)) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    Txt(l, serif(25), if (on) T.onAcc else T.ink)
                    Txt(fmtMin(max(1, kotlin.math.round(rem * p).toInt())), mono(12, 500), if (on) T.onAcc else T.ink)
                }
            }
        }
    }
}

@Composable
private fun Coin(i: Int, step: Float) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(260, easing = Ease)) }
    Box(
        Modifier.offset(x = (if (i % 2 == 1) 6 else -6).dp, y = (-(i * step)).dp).graphicsLayer { val s = .9f + .1f * a.value; scaleX = s; scaleY = s; alpha = a.value }
            .size(86.dp).drawBehind { drawCircle(Color(0xFFA8935F), radius = size.minDimension / 2, center = center.copy(y = center.y + 5.dp.toPx())) }
            .clip(CircleShape).background(T.gold).border(6.dp, Color(0xFFF1E7C9), CircleShape),
    )
}

@Composable
private fun PlayingCardView(c: PlayingCard, index: Int, hidden: Boolean) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(index * 70L); a.animateTo(1f, tween(420, easing = Ease)) }
    val m = Modifier.graphicsLayer {
        val p = a.value; alpha = p; translationY = (1 - p) * -22.dp.toPx(); rotationZ = (1 - p) * -6f; val s = .94f + .06f * p; scaleX = s; scaleY = s
    }.shadow(10.dp, RoundedCornerShape(14.dp)).size(72.dp, 104.dp).clip(RoundedCornerShape(14.dp))
    if (hidden) Box(m.background(T.f2).border(3.dp, T.paper, RoundedCornerShape(14.dp)).drawBehind {
        val step = 9.dp.toPx() * 1.4142f; var x = -size.height
        while (x < size.width) { drawLine(Color(0xFFD6C28E).copy(alpha = .45f), Offset(x, size.height), Offset(x + size.height, 0f), 2.dp.toPx()); x += step }
    })
    else {
        val col = if (c.s == "♥" || c.s == "♦") CardRed else CardInk
        val suit = c.s + "︎"
        Box(m.background(T.paper).padding(horizontal = 9.dp, vertical = 8.dp)) {
            Column { Txt(c.r, serif(27, 0f, 1f), col); Txt(suit, sans(16, 400, 1f), col) }
            Txt(suit, sans(34, 400, 1f), col, Modifier.align(Alignment.BottomEnd).offset(x = 1.dp, y = 4.dp))
        }
    }
}

@Composable
fun HandScreen(vm: AppViewModel) {
    val h = vm.hand ?: return
    vm.state.collectAsStateValue()
    val playing = h.state == "player_turn"
    val dealing = !playing && vm.dealerShown < h.dealer.size
    val shown = h.dealer.take(vm.dealerShown)
    val pt = Blackjack.total(h.player)
    val dealerLabel = if (playing) "Dealer shows ${Blackjack.total(h.dealer.take(1))}" else "Dealer ${Blackjack.total(shown)}"
    val name = vm.cfg(h.appId)?.name ?: ""
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt(if (playing) "Your move" else "Dealer plays", serif(23), T.ink, Modifier.weight(1f))
            Box(Modifier.clip(CircleShape).background(T.acc).padding(horizontal = 12.dp, vertical = 8.dp)) { Txt("${fmtMin(h.stake)} on $name", mono(13, 600), T.onAcc, maxLines = 1) }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(feltBrush()).border(1.dp, T.line2, RoundedCornerShape(30.dp)).padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Txt(dealerLabel, sans(13, 600), Color(0xFFF1E7C9))
                Row(Modifier.heightIn(min = 104.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    shown.forEachIndexed { i, c -> androidx.compose.runtime.key(i, c.r) { PlayingCardView(c, if (i < 2) i else 0, hidden = c.r == "?") } }
                }
            }
            Txt(if (!playing) "Dealer plays" else if (pt >= 17) "Stand, or one more?" else "Hit or stand", sans(13, 500), T.gold, Modifier.height(20.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.heightIn(min = 104.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    h.player.forEachIndexed { i, c -> androidx.compose.runtime.key(i) { PlayingCardView(c, if (i < 2) i else 0, hidden = false) } }
                }
                Box(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = .35f)).padding(horizontal = 14.dp, vertical = 6.dp)) { Txt("$pt", mono(15, 700), FeltText) }
            }
        }
        vm.playMsg?.let { Txt(it, sans(13, 500, 1.4f), T.neg, Modifier.padding(top = 8.dp)) }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("Hit", vm::hit, Modifier.weight(1f), enabled = playing && !vm.busy)
            Btn("Stand", vm::stand, Modifier.weight(1f), BtnKind.Secondary, enabled = playing && !vm.busy)
        }
    }
}

// ---- results ----------------------------------------------------------------------------------

private val EQUIV = listOf(15 to "a coffee and a quiet window seat", 30 to "a podcast episode and a walk to the shop", 45 to "a short run and a shower", 60 to "a full episode and then some")
private fun equiv(m: Int) = EQUIV.firstOrNull { m <= it.first }?.second ?: "a whole movie"

@Composable
private fun Confetti() {
    val t = rememberInfiniteTransition(label = "confetti")
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cols = listOf(T.onAcc, T.paper, T.accP, T.accD)
        repeat(26) { i ->
            val dur = ((2.4f + (i % 5) * .5f) * 1000).toInt()
            val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(dur, easing = LinearEasing), initialStartOffset = StartOffset(((i % 7) * 180))), label = "c$i")
            Box(
                Modifier.offset(x = maxWidth * ((i * 37) % 100) / 100f).graphicsLayer {
                    translationY = (-40f + 940f * p) * density; rotationZ = 540f * p; alpha = if (p < .1f) p / .1f else 1f
                }.size((8 + i % 3 * 4).dp, (14 + i % 4 * 4).dp).clip(RoundedCornerShape(2.dp)).background(cols[i % 4]),
            )
        }
    }
}

@Composable
fun WinScreen(vm: AppViewModel) {
    val r = vm.result ?: return
    val a = vm.cfg(r.pkg); val name = a?.name ?: ""; val left = a?.let { vm.remMin(it) } ?: 0
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, keyframes { durationMillis = 520; 0f at 0 using Ease; 1.04f at 312 using Ease; 1f at 520 }) }
    Box(Modifier.fillMaxSize().background(T.acc)) {
        Confetti()
        Page(
            padTop = 6,
            top = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Txt("BONUS MINUTES", mono(13, 700, .12f), T.onAcc, Modifier.padding(top = 34.dp))
                    Txt("+${fmtMin(r.stake)}", serif(146, -.025f, .9f), T.onAcc, Modifier.padding(top = 30.dp).graphicsLayer { val s = .9f + .1f * pop.value.coerceAtMost(1.04f) / 1.0f; scaleX = s; scaleY = s; alpha = pop.value.coerceIn(0f, 1f) })
                    Txt(if (r.stake >= left / 2f) "Big hand." else "Nicely played.", serif(39, -.015f, 1.05f), T.onAcc, Modifier.padding(top = 26.dp), TextAlign.Center)
                    Txt("That is ${equiv(r.stake)} added to $name.", sans(16, 500, 1.45f), T.onAcc, Modifier.padding(top = 12.dp).widthIn(max = 300.dp), TextAlign.Center)
                    Txt("A good place to stop.", serif(21), T.onAcc, Modifier.padding(top = 16.dp).alpha(.85f))
                }
            },
            bottom = {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(T.onAcc).padding(horizontal = 18.dp, vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Txt("$name left today", sans(15, 600), T.ink); Txt(fmtMin(left), mono(15, 600), T.ink)
                }
                Btn("Back to Play", { vm.go(Screen.play) }, Modifier.padding(top = 12.dp), BtnKind.Dark)
            },
        )
    }
}

@Composable
fun LoseScreen(vm: AppViewModel) {
    val r = vm.result ?: return
    val a = vm.cfg(r.pkg); val name = a?.name ?: ""; val left = a?.let { vm.remMin(it) } ?: 0
    val shake = remember { Animatable(0f) }
    val vignette = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { vignette.animateTo(1f, tween(900)) }
        shake.animateTo(0f, keyframes { durationMillis = 600; 0f at 0; -12f at 90; 10f at 180; -8f at 270; 6f at 360; -3f at 480; 0f at 600 })
    }
    val neg = T.neg
    Box(Modifier.fillMaxSize().background(T.bg2).drawBehind {
        drawRect(Brush.radialGradient(listOf(Color(0xFFE0A595).copy(alpha = .2f * vignette.value), Color.Transparent), center = Offset(size.width / 2, size.height), radius = size.width * .9f))
    }) {
        Page(
            padTop = 6,
            top = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Txt("SPENT", mono(13, 700, .12f), neg, Modifier.padding(top = 34.dp))
                    Txt("-${fmtMin(r.stake)}", serif(146, -.025f, .9f).copy(drawStyle = Stroke(width = 3f)), neg, Modifier.padding(top = 30.dp).graphicsLayer { translationX = shake.value * density })
                    Txt(if (left <= 0) "That was everything." else "That hand is spent.", serif(39, -.015f, 1.05f), T.ink, Modifier.padding(top = 26.dp), TextAlign.Center)
                    Txt(
                        if (left <= 0) "$name is locked until 6:00 am. Tomorrow starts fresh." else "Taken from $name. Spent for today, and tomorrow starts fresh.",
                        sans(16, 500, 1.45f), T.mute, Modifier.padding(top = 12.dp).widthIn(max = 300.dp), TextAlign.Center,
                    )
                }
            },
            bottom = {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(T.s1).border(1.dp, T.line, RoundedCornerShape(24.dp)).padding(horizontal = 18.dp, vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Txt("$name left today", sans(15, 600), T.ink); Txt(fmtMin(left), mono(15, 600), neg)
                }
                Btn("Back to Play", { vm.go(Screen.play) }, Modifier.padding(top = 12.dp))
            },
        )
    }
}

// ---- pause ------------------------------------------------------------------------------------

@Composable
fun CooloffScreen(vm: AppViewModel) {
    var chosen by remember { mutableStateOf<String?>(null) }
    val paused = vm.pausedUntil
    Page(
        top = {
            BackRow("Play", Ph.arrowLeft) { vm.back() }
            H1("Pause\nplay.", Modifier.padding(top = 14.dp))
            Body("Turn play off for a while. Your app limits keep working exactly as they do now, you just can't play a hand. No early exits.")
            Column(Modifier.padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("24 hours" to "Back tomorrow", "7 days" to "A proper reset", "30 days" to "A longer break").forEach { (l, sub) ->
                    val on = chosen == l
                    Column(
                        Modifier.fillMaxWidth().press({ if (paused == null) chosen = l }).clip(RoundedCornerShape(24.dp)).let { if (on) it.background(T.acc) else it.background(T.s2).border(1.dp, T.line, RoundedCornerShape(24.dp)) }.padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) { Txt(l, serif(23), if (on) T.onAcc else T.ink); Txt(sub, sans(13), if (on) T.onAcc else T.ink, Modifier.alpha(.8f)) }
                }
            }
            if (paused != null) Txt("Play is paused. It reopens in ${reopens(paused)}, on its own.", sans(14, 500, 1.4f), T.accT, Modifier.padding(top = 16.dp))
            else if (chosen != null) Btn("Pause for ${chosen}", { vm.pause(chosen!!) }, Modifier.padding(top = 16.dp))
        },
        bottom = {
            Txt("If gambling is hard to stop, free confidential support is available: 1-800-GAMBLER (US) or ncpgambling.org.", sans(13, 400, 1.45f), T.mute2, Modifier.fillMaxWidth().padding(top = 16.dp), TextAlign.Center)
        },
    )
}
