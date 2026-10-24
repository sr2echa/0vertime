package app.overtime

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import app.overtime.enforce.WatcherService
import app.overtime.ui.AppViewModel
import app.overtime.ui.OvertimeRoot

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    private val systemScreen = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { vm.onPermReturn() }
    private val notifPrompt = registerForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onPermReturn() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        vm.launchIntent = { systemScreen.launch(it) }
        vm.askNotifications = { if (Build.VERSION.SDK_INT >= 33) notifPrompt.launch(Manifest.permission.POST_NOTIFICATIONS) }
        handle(intent)
        setContent {
            val s by vm.state.collectAsState()
            WindowCompat.getInsetsController(window, window.decorView).apply { isAppearanceLightStatusBars = !s.dark; isAppearanceLightNavigationBars = !s.dark }
            OvertimeRoot(vm)
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    private fun handle(i: Intent?) {
        if (BuildConfig.DEBUG) i?.getStringExtra("debug_screen")?.let { vm.debugShow(it) }
        i?.getStringExtra(WatcherService.EXTRA_WARN_PKG)?.let { if (vm.state.value.onboarded) vm.openWarn(it) }
    }

    override fun onStart() { super.onStart(); vm.onStart() }
    override fun onResume() { super.onResume(); vm.onPermReturn() }
    override fun onStop() { vm.onStop(); super.onStop() }
}
