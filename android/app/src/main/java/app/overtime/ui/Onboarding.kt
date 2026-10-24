package app.overtime.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.overtime.core.fmtMin
import app.overtime.data.AppCfg
import app.overtime.data.Catalog
import app.overtime.data.Perm
import kotlin.math.cos
import kotlin.math.sin

// ---- shared page scaffolding ------------------------------------------------------------------

/**
 * A scrolling page that is at least as tall as the viewport. `top`, `mid` and `bottom` spread out the
 * leftover height, so `mid` sits centred between the two, like the prototype's flex:1 spacers.
 */
@Composable
fun Page(
    padH: Int = 24, padTop: Int = 6, padBottom: Int = 24, key: Any? = Unit,
    bottom: (@Composable ColumnScope.() -> Unit)? = null, mid: (@Composable ColumnScope.() -> Unit)? = null,
    top: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight()) {
        val minH = maxHeight
        FadeUp(key) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).heightIn(min = minH).fillMaxWidth()
                    .padding(start = padH.dp, end = padH.dp, top = padTop.dp, bottom = padBottom.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.fillMaxWidth(), content = top)
                if (mid != null) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, content = mid)
                if (bottom != null) Column(Modifier.fillMaxWidth(), content = bottom)
                else if (mid != null) androidx.compose.foundation.layout.Spacer(Modifier.height(0.dp)) // keeps `mid` centred, not pushed to the end
            }
        }
    }
}

@Composable fun H1(text: String, modifier: Modifier = Modifier, size: Int = 43, align: TextAlign? = null) =
    Txt(text, serif(size, -.015f, 1.02f), T.ink, modifier, align)

@Composable fun Body(text: String, modifier: Modifier = Modifier, size: Int = 16, align: TextAlign? = null, color: Color = T.mute) =
    Txt(text, sans(size, 400, 1.5f), color, modifier.padding(top = 12.dp), align)

@Composable
fun PermArt(icon: ImageVector, size: Int = 110, iconSize: Int = 56, radius: Int = 34, vPad: Pair<Int, Int> = 20 to 26) {
    val fl = floaty(5000, 0, -6f)
    Box(
        Modifier.padding(top = vPad.first.dp, bottom = vPad.second.dp).size(size.dp).graphicsLayer { translationY = fl.first; rotationZ = fl.second }
            .clip(RoundedCornerShape(radius.dp)).background(T.acc),
        contentAlignment = Alignment.Center,
    ) { Ic(icon, iconSize, T.onAcc) }
}

/** The design's `floaty`: drifts up 8dp and back, holding a fixed tilt. Returns (translationY px, rotation deg). */
@Composable
fun floaty(durationMs: Int, delayMs: Int, tilt: Float): Pair<Float, Float> {
    val px = androidx.compose.ui.platform.LocalDensity.current.density * 8f
    val t = rememberInfiniteTransition(label = "floaty")
    val y by t.animateFloat(
        0f, -px,
        infiniteRepeatable(tween(durationMs / 2, delayMillis = 0, easing = androidx.compose.animation.core.FastOutSlowInEasing), RepeatMode.Reverse,
            initialStartOffset = androidx.compose.animation.core.StartOffset(delayMs)),
        label = "y",
    )
    return y to tilt
}

// ---- header and footer (fixed, outside the scrolling page) ------------------------------------

@Composable
fun OnbHeader(vm: AppViewModel) {
    val idx = ONBOARDING.indexOf(vm.screen)
    val prog = animateFloatAsState(idx.toFloat() / (ONBOARDING.size - 1), tween(420, easing = Ease), label = "prog").value
    Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(44.dp).offset(x = (-10).dp).press({ vm.back() }, scale = .92f), contentAlignment = Alignment.Center) { Ic(Ph.arrowLeft, 22, T.ink) }
        Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(T.line3)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(prog).clip(CircleShape).background(T.acc))
        }
        Txt("$idx/${ONBOARDING.size - 1}", mono(13, 500), T.mute2, Modifier.width(44.dp), TextAlign.End)
    }
}

@Composable
fun OnbFooter(vm: AppViewModel) {
    val s = vm.screen
    val sel = vm.state.collectAsStateValue().apps.filter { it.on }
    data class F(val cta: String, val next: () -> Unit, val sec: String? = null, val second: () -> Unit = {}, val fine: String? = null, val enabled: Boolean = true)
    val f = when (s) {
        Screen.splash -> F("Get started", vm::nextOnboarding, "I already have an account", vm::beginSignIn, "No money. No cash value. Minutes can't be bought.")
        Screen.intro1, Screen.intro2 -> F("Next", vm::nextOnboarding)
        Screen.permUsage -> F("Open usage access", { vm.requestPerm(Perm.USAGE) })
        Screen.permOverlay -> F("Allow display over apps", { vm.requestPerm(Perm.OVERLAY) })
        Screen.permAdmin -> F("Activate device admin", { vm.requestPerm(Perm.ADMIN) })
        Screen.permNotif -> F("Turn on alerts", { vm.requestPerm(Perm.NOTIF) }, "Not now", vm::skipNotifications)
        Screen.permCheck -> F(
            if (vm.fromSettings) "Done" else "Continue",
            { if (vm.requiredOk) { if (vm.fromSettings) vm.go(Screen.settings) else vm.nextOnboarding() } },
            "Check again", vm::refreshPerms, enabled = vm.requiredOk,
        )
        Screen.ready -> F("Open Overtime", vm::finishOnboarding)
        else -> F("Continue", { if (s != Screen.apps || sel.isNotEmpty()) vm.nextOnboarding() }, enabled = s != Screen.apps || sel.isNotEmpty())
    }
    Column(Modifier.fillMaxWidth().background(T.bg).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Btn(f.cta, f.next, enabled = f.enabled)
        if (f.sec != null) GhostBtn(f.sec, f.second)
        if (f.fine != null) Txt(f.fine, sans(12, 400, 1.4f), T.mute2, Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), TextAlign.Center)
    }
}

// ---- screens ----------------------------------------------------------------------------------

@Composable
fun WelcomeScreen() {
    val spin = rememberInfiniteTransition(label = "orbit").animateFloat(0f, 360f, infiniteRepeatable(tween(36000, easing = LinearEasing)), label = "a").value
    Page(
        padTop = 2,
        mid = {
            Box(Modifier.fillMaxWidth().heightIn(min = 330.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(268.dp).border(1.dp, T.line2, CircleShape))
                // three tiles ride the ring, 120 degrees apart (the prototype delays them by 12s of a 36s turn)
                listOf("Ig" to "com.instagram.android", "Yt" to "com.google.android.youtube", "Tt" to "com.zhiliaoapp.musically").forEachIndexed { i, (ini, pkg) ->
                    val a = Math.toRadians((spin + i * 120.0))
                    Box(Modifier.offset(x = (134 * sin(a)).dp, y = (-134 * cos(a)).dp)) { AppTile(pkg, ini, 32) }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Txt("1h 36m", serif(64, -.02f, 1f), T.ink)
                    Txt("left today", sans(14), T.mute, Modifier.padding(top = 8.dp))
                }
            }
        },
        top = { Txt("overtime", serif(28, -.015f), T.accT, Modifier.padding(top = 8.dp)) },
        bottom = {
            H1("Less screen.\nMore day.")
            Body("A time limit for every app, with a quiet twist at the end of the day.", Modifier.padding(bottom = 6.dp))
        },
    )
}

@Composable
fun Intro1Screen() = Page {
    Card(Modifier.padding(top = 12.dp, bottom = 22.dp).fillMaxWidth(), PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
        Column {
            listOf(Triple("Instagram" to "Ig", 68 to "19m left", false), Triple("TikTok" to "Tt", 100 to "Locked", true), Triple("YouTube" to "Yt", 42 to "52m left", false)).forEachIndexed { i, (n, p, lk) ->
                val mockPkg = mapOf("Ig" to "com.instagram.android", "Tt" to "com.zhiliaoapp.musically", "Yt" to "com.google.android.youtube")[n.second]
                if (i > 0) HLine()
                Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppTile(mockPkg, n.second, 38, !lk)
                    Column(Modifier.weight(1f)) { Txt(n.first, sans(15, 500), T.ink); Track(p.first / 100f, if (lk) T.neg else T.acc, 4, Modifier.padding(top = 6.dp), animate = false) }
                    Txt(p.second, mono(13, 600), if (lk) T.neg else T.ink)
                }
            }
        }
    }
    H1("A limit for\nevery app.")
    Body("Give each app its own daily time. Overtime counts it, shows you where it goes, and locks the app when it runs out.")
}

@Composable
fun Intro2Screen() = Page {
    val a = floaty(5000, 0, -3f); val b = floaty(5000, 1000, 3f)
    Row(Modifier.padding(top = 12.dp, bottom = 18.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.weight(1f).graphicsLayer { translationY = a.first; rotationZ = a.second }.clip(RoundedCornerShape(26.dp)).background(T.acc).padding(horizontal = 16.dp, vertical = 18.dp),
        ) {
            Txt("BONUS", mono(12, 600, .06f), T.onAcc)
            Txt("20m", serif(46, 0f, 1f), T.onAcc, Modifier.padding(top = 30.dp))
            Txt("becomes 40m", serif(17), T.onAcc, Modifier.padding(top = 4.dp))
        }
        Column(
            Modifier.weight(1f).graphicsLayer { translationY = b.first; rotationZ = b.second }.clip(RoundedCornerShape(26.dp)).background(T.s1)
                .border(2.dp, T.line2, RoundedCornerShape(26.dp)).padding(horizontal = 16.dp, vertical = 18.dp),
        ) {
            Txt("SPENT", mono(12, 600, .06f), T.neg)
            Txt("20m", serif(46, 0f, 1f), T.ink, Modifier.padding(top = 30.dp))
            Txt("becomes 0", serif(17), T.neg, Modifier.padding(top = 4.dp))
        }
    }
    H1("An optional twist.")
    Body("Separate from your limits. If you choose, play one hand of blackjack with the time left on an app. Win and it doubles, lose and it is spent for the day. It plays on your phone with no account; a free account adds the shared pool. You can pause it any time. Minutes only, never money.")
}

@Composable
fun LimitScreen(vm: AppViewModel) {
    val def = vm.state.collectAsStateValue().defLimit
    Page(
        top = { H1("Time per app,\nper day."); Body("Start with one limit for every app. You can tune each app after.") },
        mid = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(26.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RoundBtn(Ph.minus, { vm.setDefaultLimit(def - 15) })
                    Txt(fmtMin(def), serif(68), T.ink, Modifier.widthIn(min = 190.dp), TextAlign.Center)
                    RoundBtn(Ph.plus, { vm.setDefaultLimit(def + 15) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(30, 45, 60, 90).forEach { Pill(fmtMin(it), def == it, { vm.setDefaultLimit(it) }) } }
                Txt(if (def <= 30) "Strict. We respect that." else if (def <= 60) "A solid, honest limit." else "Generous. You will notice.", sans(14), T.mute2, align = TextAlign.Center)
            }
        },
    )
}

@Composable
fun PickAppsScreen(vm: AppViewModel) {
    val apps = vm.state.collectAsStateValue().apps
    Page {
        H1("Which apps\ncount?")
        Body("Pick the apps you want limits on.")
        Column(Modifier.padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            apps.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { a ->
                        Column(Modifier.weight(1f).press({ vm.toggleApp(a.pkg) }), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(60.dp)) {
                                AppTile(a.pkg, Catalog.initialsOf(a.name), 60, a.on)
                                if (a.on) {
                                    Box(Modifier.size(60.dp).border(2.dp, T.acc, RoundedCornerShape(20.dp)))
                                    Box(Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-5).dp).size(22.dp).clip(CircleShape).background(T.acc), contentAlignment = Alignment.Center) {
                                        Ic(Ph.Fill.check, 16, T.onAcc)
                                    }
                                }
                            }
                            Txt(a.name, sans(12, 500), T.ink, align = TextAlign.Center, maxLines = 1)
                        }
                    }
                    repeat(4 - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
        Txt("${apps.count { it.on }} selected", sans(14), T.mute2, Modifier.fillMaxWidth().padding(top = 18.dp), TextAlign.Center)
    }
}

@Composable
fun TuneScreen(vm: AppViewModel) {
    val on = vm.state.collectAsStateValue().apps.filter { it.on }
    Page {
        H1("Tune each app.")
        Body("Social apps might get less than a video app. Change any of these later.")
        Card(Modifier.padding(top = 20.dp).fillMaxWidth(), PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            Column {
                on.forEachIndexed { i, a ->
                    if (i > 0) HLine()
                    Row(Modifier.heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AppTile(a.pkg, Catalog.initialsOf(a.name), 38)
                        Txt(a.name, sans(15, 500), T.ink, Modifier.weight(1f), maxLines = 1)
                        RoundBtn(Ph.minus, { vm.tune(a.pkg, -5) }, 34, small = true)
                        Txt(fmtMin(a.limit), mono(14, 600), T.ink, Modifier.widthIn(min = 52.dp), TextAlign.Center)
                        RoundBtn(Ph.plus, { vm.tune(a.pkg, 5) }, 34, small = true)
                    }
                }
            }
        }
    }
}

@Composable
fun EssentialsScreen() = Page {
    H1("Always\navailable.")
    Body("These never lock, even at zero, so limits never get in the way of real life.")
    val items = listOf(Ph.phone to "Calls & emergency", Ph.map to "Maps", Ph.chat to "Messages", Ph.bank to "Banking", Ph.password to "One-time codes", Ph.heartbeat to "Health")
    Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (icon, label) ->
                    Card(Modifier.weight(1f), PaddingValues(horizontal = 14.dp, vertical = 16.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { Ic(icon, 24, T.accT); Txt(label, sans(15, 500), T.ink) }
                    }
                }
            }
        }
    }
}

private class PermDef(val perm: Perm, val title: String, val sub: String, val icon: ImageVector, val required: Boolean)

private val permDefs = listOf(
    PermDef(Perm.USAGE, "Usage access", "Counts minutes in each app you picked", Ph.hourglass, true),
    PermDef(Perm.OVERLAY, "Display over other apps", "Shows the lock screen at the limit", Ph.lockKey, true),
    PermDef(Perm.ADMIN, "Device admin", "Stops Overtime being uninstalled", Ph.shieldCheck, true),
    PermDef(Perm.NOTIF, "Notifications", "A heads up at 15 minutes left", Ph.bell, false),
)

@Composable
private fun StatusLabel(vm: AppViewModel, d: PermDef) {
    val ok = vm.perms[d.perm] == true
    val asked = d.perm in vm.asked
    val (icon, color, label) = when {
        ok -> Triple(Ph.Fill.check, T.accT, "Granted")
        asked -> if (d.required) Triple(Ph.Fill.warning, T.neg, "Needed") else Triple(Ph.minusCircle, T.mute2, "Skipped")
        else -> Triple(Ph.circleDashed, T.mute2, if (d.required) "Required" else "Optional")
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Ic(icon, 16, color); Txt(label, sans(12, 600), color) }
}

@Composable
private fun PermCard(vm: AppViewModel, d: PermDef, fix: Boolean) {
    Card(Modifier.fillMaxWidth(), PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(T.s1), contentAlignment = Alignment.Center) { Ic(d.icon, 20, T.accT) }
            Column(Modifier.weight(1f)) { Txt(d.title, sans(15, 600), T.ink); Txt(d.sub, sans(13, 400, 1.35f), T.mute, Modifier.padding(top = 2.dp)) }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusLabel(vm, d)
                if (fix) {
                    val ok = vm.perms[d.perm] == true
                    if (!ok) SmallAction(if (d.perm in vm.asked) "Fix" else "Allow") { vm.requestPerm(d.perm) }
                }
            }
        }
    }
}

@Composable
private fun SmallAction(label: String, enabled: Boolean = true, onClick: () -> Unit) =
    Box(Modifier.height(30.dp).alpha(if (enabled) 1f else .4f).press(onClick, enabled).clip(CircleShape).background(T.acc).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Txt(label, sans(12, 600), T.onAcc)
    }

@Composable
fun PermIntroScreen(vm: AppViewModel) = Page {
    H1("Four things\nto switch on.")
    Body("Overtime needs these to count time per app, lock apps and keep limits in place. Nothing inside your apps is read.")
    Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { permDefs.forEach { PermCard(vm, it, fix = false) } }
}

@Composable
private fun PermPage(art: ImageVector, title: String, body: String, bullets: List<String>, deniedText: String, vm: AppViewModel) = Page {
    PermArt(art)
    H1(title)
    Body(body)
    Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        bullets.forEach {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Ic(Ph.checkCircle, 20, T.accT, Modifier.padding(top = 1.dp)); Txt(it, sans(15, 500, 1.35f), T.ink)
            }
        }
    }
    if (vm.denied) Txt(deniedText, sans(14, 500, 1.4f), T.neg, Modifier.padding(top = 18.dp))
}

@Composable fun PermUsageScreen(vm: AppViewModel) = PermPage(
    Ph.Fill.hourglass, "Let us see your screen time.", "Overtime uses Android usage access to count minutes in each app you picked.",
    listOf("Only minutes are counted", "Nothing inside your apps is read"), "Overtime can't count your time without this. Turn it on to continue.", vm,
)

@Composable fun PermOverlayScreen(vm: AppViewModel) = PermPage(
    Ph.Fill.lockKey, "Show over\nother apps.", "When an app hits its limit, Overtime puts a lock screen over it. Without this, nothing can lock it.",
    listOf("Only shows at the limit", "Calls and essentials stay available"), "Without this, apps can't be locked. Turn it on to continue.", vm,
)

@Composable fun PermAdminScreen(vm: AppViewModel) = PermPage(
    Ph.Fill.shield, "Keep your limits\nin place.", "Overtime asks for device admin so it cannot be uninstalled or switched off in a weak moment.",
    listOf("Uninstalling is blocked while limits are on", "It only protects Overtime, nothing else on your phone", "You can see and manage it in Settings"),
    "Without this, Overtime can be removed in a weak moment. Turn it on to continue.", vm,
)

@Composable
fun PermNotifScreen(vm: AppViewModel) = Page {
    val first = vm.state.collectAsStateValue().apps.firstOrNull { it.on }?.name ?: "Instagram"
    PermArt(Ph.Fill.bell)
    H1("Gentle alerts.")
    Body("A heads up when an app is down to 15 minutes, so a lock never surprises you.")
    Row(
        Modifier.padding(top = 22.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(T.s2).border(1.dp, T.line, RoundedCornerShape(22.dp)).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(T.acc), contentAlignment = Alignment.Center) { Txt("o", serif(23), T.onAcc) }
        Column { Txt("Overtime", sans(14, 600), T.ink); Txt("$first: 15 minutes left today.", sans(14), T.mute) }
    }
}

@Composable
fun PermCheckScreen(vm: AppViewModel) {
    val ok = vm.requiredOk
    Page {
        Box(Modifier.padding(top = 10.dp, bottom = 22.dp)) { PermArt(if (ok) Ph.Fill.check else Ph.Fill.warning, 84, 42, 28, 0 to 0) }
        H1(if (ok) "All set." else "Almost\nthere.")
        Body(if (ok) "Everything Overtime needs is switched on. You can change these any time in Settings." else "Overtime can't count, lock or protect your limits without the items marked Needed. Tap Fix to turn them on.")
        Column(Modifier.padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { permDefs.forEach { PermCard(vm, it, fix = true) } }
    }
}

@Composable
fun ReadyScreen(vm: AppViewModel) {
    val n = vm.state.collectAsStateValue().apps.count { it.on }
    val pulse = rememberInfiniteTransition(label = "heat").animateFloat(0f, 1f, infiniteRepeatable(tween(4000, easing = androidx.compose.animation.core.FastOutLinearInEasing)), label = "p").value
    val accent = T.acc
    Page(top = {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.padding(top = 34.dp, bottom = 26.dp).size(230.dp)
                    .drawBehind { drawCircle(accent.copy(alpha = .45f * (1f - pulse)), radius = size.minDimension / 2 + 10.dp.toPx() * pulse) }
                    .clip(CircleShape).background(T.acc),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Txt("$n", serif(71, 0f, 1f), T.onAcc)
                    Txt("apps limited", serif(19), T.onAcc, Modifier.padding(top = 6.dp))
                }
            }
            H1("You're set.", align = TextAlign.Center)
            Body("Limits reset every morning at 6:00 am. Tap any app to see its usage and change its limit.", Modifier.widthIn(max = 290.dp), align = TextAlign.Center)
        }
    })
}
