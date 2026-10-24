package app.overtime.enforce

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.overtime.OvertimeApp
import app.overtime.data.Catalog
import app.overtime.ui.LockedScreen
import app.overtime.ui.OvertimeTheme

/** Full-screen "App locked" shown over the limited app. Any exit goes Home, never back into the app. */
class LockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = (application as OvertimeApp).store
        setContent {
            val s by store.state.collectAsState()
            val pkg = intent.getStringExtra(EXTRA_PKG) ?: ""
            val name = s.apps.firstOrNull { it.pkg == pkg }?.name ?: Catalog.labelOf(this, pkg)
            OvertimeTheme(s.dark, s.accent) {
                BackHandler { goHome() }
                LockedScreen(name = name, onHome = ::goHome)
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent) }

    override fun onResume() { super.onResume(); showing = true }
    override fun onPause() { showing = false; super.onPause() }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finishAndRemoveTask()
    }

    companion object {
        private const val EXTRA_PKG = "pkg"
        @Volatile var showing = false // true only while the lock screen is in front
        private var lastLaunch = 0L

        fun show(ctx: Context, pkg: String) {
            val now = System.currentTimeMillis()
            if (showing || now - lastLaunch < 2000) return
            lastLaunch = now
            ctx.startActivity(Intent(ctx, LockActivity::class.java).putExtra(EXTRA_PKG, pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }
    }
}
