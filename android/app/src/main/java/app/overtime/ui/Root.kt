package app.overtime.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import app.overtime.data.State as AppState
import kotlinx.coroutines.flow.StateFlow

@Composable
fun StateFlow<AppState>.collectAsStateValue(): AppState = collectAsState().value

@Composable
fun OvertimeRoot(vm: AppViewModel) {
    val s by vm.state.collectAsState()
    val screen = vm.screen
    OvertimeTheme(s.dark, s.accent) {
        BackHandler(enabled = true) { vm.back() }
        val full = screen == Screen.win || screen == Screen.lose
        val bg = when (screen) { Screen.win -> T.acc; Screen.lose -> T.bg2; else -> T.bg }
        val onb = screen in ONBOARDING
        Column(Modifier.fillMaxSize().background(bg).statusBarsPadding()) {
            if (onb && screen != Screen.splash && screen != Screen.ready) OnbHeader(vm)
            Box(Modifier.weight(1f)) {
                when (screen) {
                    Screen.splash -> WelcomeScreen()
                    Screen.intro1 -> Intro1Screen()
                    Screen.intro2 -> Intro2Screen()
                    Screen.limit -> LimitScreen(vm)
                    Screen.apps -> PickAppsScreen(vm)
                    Screen.appLimits -> TuneScreen(vm)
                    Screen.essentials -> EssentialsScreen()
                    Screen.permIntro -> PermIntroScreen(vm)
                    Screen.permUsage -> PermUsageScreen(vm)
                    Screen.permOverlay -> PermOverlayScreen(vm)
                    Screen.permAdmin -> PermAdminScreen(vm)
                    Screen.permNotif -> PermNotifScreen(vm)
                    Screen.permCheck -> PermCheckScreen(vm)
                    Screen.ready -> ReadyScreen(vm)
                    Screen.home -> HomeScreen(vm)
                    Screen.app -> AppDetailScreen(vm)
                    Screen.warn -> WarnScreen(vm)
                    Screen.locked -> LockedScreen(vm.cfg(vm.curPkg)?.name ?: "This app", { vm.go(Screen.home) }, if (app.overtime.BuildConfig.DEBUG) vm::demoNewDay else null)
                    Screen.playIntro -> PlayIntroScreen(vm)
                    Screen.account -> AccountScreen(vm)
                    Screen.play -> PlayHubScreen(vm)
                    Screen.friend -> FriendScreen(vm)
                    Screen.bet -> BetScreen(vm)
                    Screen.hand -> HandScreen(vm)
                    Screen.win -> WinScreen(vm)
                    Screen.lose -> LoseScreen(vm)
                    Screen.cooloff -> CooloffScreen(vm)
                    Screen.settings -> SettingsScreen(vm)
                }
            }
            if (onb) OnbFooter(vm) else if (screen in setOf(Screen.home, Screen.app, Screen.playIntro, Screen.play, Screen.friend)) TabBar(vm)
            else if (full || screen != Screen.locked) Box(Modifier.navigationBarsPadding())
        }
    }
}
