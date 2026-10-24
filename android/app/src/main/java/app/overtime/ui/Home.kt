package app.overtime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.overtime.BuildConfig
import app.overtime.core.Day
import app.overtime.core.fmtMin
import app.overtime.data.AppCfg
import app.overtime.data.Catalog
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

@Composable
fun ProfileButton(vm: AppViewModel, from: Screen) {
    val s = vm.state.collectAsStateValue()
    Box(
        Modifier.size(42.dp).press({ vm.openSettings(from) }).clip(CircleShape).background(T.s2).border(1.dp, T.line2, CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (s.token != null) Txt((s.handle.ifEmpty { "M" }).take(1), serif(21), T.ink) else Ic(Ph.user, 18, T.ink) }
}

@Composable
fun HomeScreen(vm: AppViewModel) {
    val s = vm.state.collectAsStateValue()
    val on = vm.onApps()
    val totalRem = on.sumOf { vm.remMin(it) }
    val totalUsed = on.sumOf { vm.usedMin(it) }
    Page(padTop = 6, padBottom = 22) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
            Column {
                Txt(SimpleDateFormat("EEEE", Locale.getDefault()).format(Date()), sans(14, 500), T.mute2)
                Txt("Today", serif(34, -.015f), T.ink)
            }
            ProfileButton(vm, Screen.home)
        }
        Column(Modifier.padding(top = 36.dp, bottom = 34.dp)) {
            Txt(fmtMin(totalRem), serif(80, -.02f, 1f), T.ink)
            Txt("left across ${on.size} apps. ${fmtMin(totalUsed)} used.", sans(15), T.mute, Modifier.padding(top = 8.dp))
        }
        if (!vm.usageOk) Txt("Usage access is off, so minutes can't be counted. Tap to fix.", sans(13, 500, 1.4f), T.neg, Modifier.padding(bottom = 14.dp).press({ vm.openPermCheck() }, scale = .99f))
        if (on.isEmpty()) Txt("No apps are limited today. Pick apps in Settings.", sans(15, 400, 1.5f), T.mute2)
        on.forEach { a -> AppRow(vm, a) }
        if (BuildConfig.DEBUG) Row(Modifier.fillMaxWidth().padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally)) {
            Txt("Demo: use 15m", sans(12, 500).copy(textDecoration = TextDecoration.Underline), T.mute2, Modifier.press({ vm.demoUse15() }))
            Txt("Demo: 15m warning", sans(12, 500).copy(textDecoration = TextDecoration.Underline), T.mute2, Modifier.press({ vm.demoWarn() }))
        }
    }
}

@Composable
private fun AppRow(vm: AppViewModel, a: AppCfg) {
    val r = vm.remMin(a); val lk = r <= 0; val near = r in 1..15
    val frac = vm.used(a) / (vm.limitMin(a) * 60f).coerceAtLeast(1f)
    Column(Modifier.fillMaxWidth().press({ vm.openApp(a.pkg) }, scale = .985f)) {
        HLine()
        Row(Modifier.padding(vertical = 15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            AppTile(a.pkg, Catalog.initialsOf(a.name), 40, !lk)
            Column(Modifier.weight(1f)) {
                Txt(a.name, sans(16, 500), T.ink, maxLines = 1)
                Track(frac, if (lk || near) T.neg else T.acc, 3, Modifier.padding(top = 9.dp))
            }
            Txt(if (lk) "Locked" else "${fmtMin(r)} left", mono(13, 500), if (lk || near) T.neg else T.ink, Modifier.widthIn(min = 64.dp), TextAlign.End)
        }
    }
}

private val PEAKS = listOf("night", "night", "early morning", "morning", "late morning", "midday", "afternoon", "afternoon", "evening", "evening", "late evening", "night")

@Composable
fun AppDetailScreen(vm: AppViewModel) {
    val a = vm.cfg(vm.curPkg) ?: return
    vm.state.collectAsStateValue()
    val rem = vm.remMin(a); val lk = rem <= 0; val lim = vm.limitMin(a); val hot = lk || rem <= 15
    val h = vm.history
    val week = (h?.week?.toList() ?: List(7) { 0 }).toMutableList().also { it[6] = vm.usedMin(a) }
    val hours = h?.hours?.toList() ?: List(12) { 0 }
    val peakI = hours.indices.maxByOrNull { hours[it] } ?: 0
    val maxW = (max(lim, week.max()) * 1.08f).coerceAtLeast(1f)
    val dayLetters = remember {
        val c = Calendar.getInstance(); val l = "SMTWTFS"
        List(7) { i -> c.timeInMillis.let { t -> Calendar.getInstance().apply { timeInMillis = Day.start(); add(Calendar.DAY_OF_YEAR, i - 6) }.get(Calendar.DAY_OF_WEEK) }.let { l[it - 1].toString() } }
    }
    Page(padH = 24, padTop = 2, padBottom = 28) {
        BackRow("Apps", Ph.arrowLeft) { vm.go(Screen.home) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            AppTile(a.pkg, Catalog.initialsOf(a.name), 58, !lk); Txt(a.name, serif(36, -.015f), T.ink, maxLines = 1)
        }
        Row(Modifier.padding(top = 26.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Txt(if (lk) "0m" else fmtMin(rem), serif(62, 0f, 1f), if (hot) T.neg else T.ink)
            Txt("left of ${fmtMin(lim)}", sans(15), T.mute, Modifier.padding(bottom = 6.dp))
        }
        Track(vm.used(a) / (lim * 60f).coerceAtLeast(1f), if (hot) T.neg else T.acc, 4, Modifier.padding(top = 14.dp))

        Txt("Last 7 days", serif(20), T.ink, Modifier.padding(top = 32.dp, bottom = 10.dp))
        Box(Modifier.fillMaxWidth().height(150.dp)) {
            val lineY = (24 + lim / maxW * 118).dp
            Box(Modifier.align(Alignment.BottomStart).offset(y = -lineY).fillMaxWidth().dashedTop(T.line2).height(1.dp))
            Txt("limit", sans(11, 500), T.mute2, Modifier.align(Alignment.BottomEnd).offset(y = -(lineY + 4.dp)))
            Row(Modifier.fillMaxWidth().align(Alignment.BottomCenter), verticalAlignment = Alignment.Bottom) {
                week.forEachIndexed { i, v ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Bar(22, (v / maxW * 118).coerceAtLeast(6f).dp, if (i == 6) T.acc else T.line2)
                        Txt(dayLetters[i], sans(12, 500), T.mute2)
                    }
                }
            }
        }

        Txt("When you use it", serif(20), T.ink, Modifier.padding(top = 30.dp, bottom = 10.dp))
        val maxH = hours.max().coerceAtLeast(1)
        Row(Modifier.fillMaxWidth().height(84.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            hours.forEachIndexed { i, v -> Box(Modifier.size(18.dp, (v.toFloat() / maxH * 84).coerceAtLeast(6f).dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).background(if (i == peakI && maxH > 1) T.acc else T.line2)) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) { listOf("12 am", "6 am", "12 pm", "6 pm").forEach { Txt(it, sans(11, 500), T.mute2) } }
        Txt(if (maxH > 1) "Busiest in the ${PEAKS[peakI]}." else "Not enough use yet to show a pattern.", sans(14), T.mute, Modifier.padding(top = 10.dp))
        HLine(modifier = Modifier.padding(top = 22.dp))
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("Daily average" to fmtMin(week.sum() / 7), "Opens today" to "${h?.opens ?: 0}", "Longest session" to fmtMin(h?.longestMin ?: 0)).forEach { (l, v) ->
                Column(Modifier.weight(1f)) { Txt(l, sans(12), T.mute2); Txt(v, mono(17, 600), T.ink, Modifier.padding(top = 6.dp)) }
            }
        }

        Txt("Limit", serif(20), T.ink, Modifier.padding(top = 32.dp, bottom = 4.dp))
        HLine()
        Row(Modifier.fillMaxWidth().height(66.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Txt("Daily limit", sans(16, 500), T.ink)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundBtn(Ph.minus, { vm.lowerLimit(a) }, 34, small = true)
                Txt(fmtMin(lim), mono(15, 600), T.ink, Modifier.widthIn(min = 62.dp), TextAlign.Center)
                RoundBtn(Ph.plus, { vm.raiseLimit(a) }, 34, small = true, enabled = !lk)
            }
        }
        if (lk) Txt("Locked for today. A limit can only go up while there is time left.", sans(13, 400, 1.4f), T.neg, Modifier.padding(bottom = 14.dp))
        HLine()
        Column(Modifier.padding(vertical = 14.dp)) {
            Txt("Applies on", sans(16, 500), T.ink, Modifier.padding(bottom = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Every day", "Weekdays", "Weekends").forEach { d -> Pill(d, a.days == d, { vm.patchApp(a.pkg) { it.copy(days = d) } }, small = true) } }
        }
        ToggleRow("Lock at limit", "Close the app when time runs out", a.lock, { vm.patchApp(a.pkg) { it.copy(lock = !it.lock) } }, 64)
        ToggleRow("Heads up at 15 minutes", "A quiet notification", a.remind, { vm.patchApp(a.pkg) { it.copy(remind = !it.remind) } }, 64)
    }
}

@Composable
fun WarnScreen(vm: AppViewModel) {
    val a = vm.cfg(vm.curPkg)
    val name = a?.name ?: "this app"
    val left = a?.let { vm.remMin(it) } ?: 15
    Page(
        top = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.padding(top = 32.dp)) { AppTile(a?.pkg, Catalog.initialsOf(name), 58) }
                Txt(fmtMin(left), serif(120, -.025f, 1f), T.ink, Modifier.padding(top = 22.dp))
                Txt("left on $name today", sans(16, 500), T.mute, Modifier.padding(top = 8.dp), maxLines = 1)
                Body("It locks at zero and opens again at 6:00 am. Calls, maps and messages stay on.", Modifier.widthIn(max = 280.dp), align = TextAlign.Center)
            }
        },
        bottom = {
            Btn("Okay", { vm.go(Screen.home) })
            GhostBtn("Change this limit", { vm.go(Screen.app) })
        },
    )
}

/** The lock screen. Shared by the in-app preview and LockActivity, which covers the limited app. */
@Composable
fun LockedScreen(name: String, onHome: () -> Unit, onDemo: (() -> Unit)? = null) {
    Box(Modifier.fillMaxWidth().background(T.bg)) {
        Page(
            top = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.padding(top = 96.dp).size(150.dp).border(1.dp, T.line2, CircleShape), contentAlignment = Alignment.Center) { Ic(Ph.lockSimple, 52, T.accT) }
                    H1("$name is\nlocked.", Modifier.padding(top = 34.dp), align = TextAlign.Center)
                    Body("Back at 6:00 am. Calls, maps and messages still work.", Modifier.widthIn(max = 280.dp), align = TextAlign.Center)
                    Txt("Opens in ${Day.untilReset()}", mono(14, 500), T.mute2, Modifier.padding(top = 18.dp))
                }
            },
            bottom = {
                Btn("Back to home", onHome)
                if (onDemo != null) GhostBtn("Demo: start a new day", onDemo)
            },
        )
    }
}

@Composable
fun TabBar(vm: AppViewModel) {
    Row(Modifier.fillMaxWidth().background(T.bg).navigationBarsPadding().padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)) {
        listOf("Apps" to (vm.screen in HOME_GROUP), "Play" to (vm.screen in PLAY_GROUP)).forEachIndexed { i, (label, on) ->
            Column(Modifier.weight(1f).press({ vm.tab(i == 0) }, scale = .94f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Txt(label, serif(22), if (on) T.ink else T.mute2)
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (on) T.acc else androidx.compose.ui.graphics.Color.Transparent))
            }
        }
    }
}
