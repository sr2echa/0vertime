package app.overtime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.overtime.data.Perm

@Composable
private fun NavRow(title: String, sub: String, subColor: Color, onClick: () -> Unit, divider: Boolean) {
    Column {
        if (divider) HLine()
        Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).press(onClick, scale = .99f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) { Txt(title, sans(16, 500), T.ink); Txt(sub, sans(13, 400, 1.35f), subColor, Modifier.padding(top = 2.dp)) }
            Ic(Ph.caretRight, 20, T.mute2)
        }
    }
}

@Composable
private fun SectionTitle(text: String) = Txt(text, serif(19), T.ink, Modifier.padding(top = 22.dp, bottom = 8.dp))

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val s = vm.state.collectAsStateValue()
    val perms = vm.perms
    val review = Perm.entries.count { perms[it] != true }
    val adminOn = perms[Perm.ADMIN] == true
    Page(padH = 22, padTop = 6, padBottom = 22) {
        BackRow("Back", Ph.arrowLeft) { vm.settingsBack() }
        Txt("Settings", serif(34, -.015f), T.ink)
        Card(Modifier.padding(top = 14.dp).fillMaxWidth(), PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            Column {
                Row(Modifier.fillMaxWidth().heightIn(min = 62.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Txt("Appearance", sans(16, 500), T.ink)
                    Row(Modifier.clip(CircleShape).background(T.s1).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf(true to "Dark", false to "Light").forEach { (d, l) ->
                            val on = s.dark == d
                            Box(Modifier.heightIn(min = 34.dp).press({ vm.setDark(d) }).clip(CircleShape).background(if (on) T.acc else Color.Transparent).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                                Txt(l, sans(13, 600), if (on) T.onAcc else T.mute2)
                            }
                        }
                    }
                }
                HLine()
                Row(Modifier.fillMaxWidth().heightIn(min = 62.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Txt("Accent", sans(16, 500), T.ink)
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Accents.forEach { a ->
                            val col = (if (s.dark) a.dark else a.light)[0]; val on = a.key == s.accent
                            Box(
                                Modifier.size(26.dp).press({ vm.setAccent(a.key) }, scale = .9f).drawBehind {
                                    if (on) { drawCircle(col, radius = size.minDimension / 2 + 4.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx())) }
                                }.clip(CircleShape).background(col),
                            )
                        }
                    }
                }
                ToggleRow("Heads up alerts", "At 15 minutes left on any app", s.remindOn, { vm.setRemind(!s.remindOn) })
                ToggleRow("Lock apps at limit", "Display over other apps", s.shieldOn, { vm.setShield(!s.shieldOn) })
                ToggleRow("Confirm before committing all", "Extra tap when committing everything", s.confirmAll, { vm.setConfirmAll(!s.confirmAll) })
            }
        }
        SectionTitle("Protection")
        Card(Modifier.fillMaxWidth(), PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            Column {
                NavRow("Permissions", if (review == 0) "All granted" else "$review to review", if (review == 0) T.mute2 else T.neg, { vm.openPermCheck() }, false)
                NavRow(
                    "Uninstall protection",
                    if (adminOn) "On. Overtime can't be uninstalled while this is on." else "Off. Tap to turn on.",
                    T.mute2, { vm.openPermCheck() }, true,
                )
            }
        }
        SectionTitle("Account")
        Card(Modifier.fillMaxWidth(), PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            NavRow(
                if (s.token != null) s.handle else "Create account",
                if (s.token != null) "Signed in. Used for the pool, friends and the focus board." else "Only needed for the pool and friends. Playing on this phone needs none.",
                T.mute2, { if (s.token != null) vm.go(Screen.play) else vm.beginCreate() }, false,
            )
        }
        SectionTitle("Responsible play")
        Card(Modifier.fillMaxWidth(), PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            Column {
                Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).press({ vm.cycleCap() }, scale = .99f), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Txt("Hands per day", sans(16, 500), T.ink)
                    Txt(vm.capLabel, mono(14, 600), T.accT)
                }
                NavRow("Pause play", "Also on the Play page", T.mute2, { vm.go(Screen.cooloff) }, true)
                HLine()
                Column(Modifier.padding(vertical = 14.dp)) {
                    Txt("Need support?", sans(16, 500), T.ink)
                    Txt("Free, confidential help: 1-800-GAMBLER (US) or ncpgambling.org", sans(13, 400, 1.4f), T.mute2, Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}
