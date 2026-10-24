package app.overtime.enforce

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.overtime.MainActivity
import app.overtime.OvertimeApp
import app.overtime.R
import app.overtime.core.fmtMin
import app.overtime.data.Perm
import app.overtime.data.Perms
import app.overtime.data.hasUsageAccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

const val WARN_AT_SEC = 15 * 60

/** Counts minutes in limited apps, warns at 15 minutes left, and covers an app with LockActivity at zero. */
class WatcherService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels(this)
        val n = NotificationCompat.Builder(this, CH_WATCHER)
            .setSmallIcon(R.drawable.ic_stat).setOngoing(true).setSilent(true)
            .setContentTitle(getString(R.string.watcher_title)).setContentText(getString(R.string.watcher_text))
            .setCategory(Notification.CATEGORY_SERVICE)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .build()
        ServiceCompat.startForeground(this, 1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        if (loop?.isActive != true) loop = scope.launch { while (isActive) { runCatching { tick() }; delay(if (interactive()) 1000 else 5000) } }
        return START_STICKY
    }

    override fun onDestroy() { scope.cancel() }

    private fun interactive() = (getSystemService(POWER_SERVICE) as PowerManager).isInteractive

    private fun tick() {
        val app = application as OvertimeApp
        app.closeDayIfNeeded()
        if (!hasUsageAccess(this) || !app.store.state.value.onboarded) return
        val snap = app.usage.refresh()
        val s = app.store.state.value
        for (cfg in s.apps) {
            if (!cfg.on || !cfg.appliesToday()) continue
            val used = (snap.seconds[cfg.pkg] ?: 0) + (s.debugUsedSec[cfg.pkg] ?: 0)
            val left = s.effLimit(cfg) * 60 - used
            if (left <= 0 && cfg.lock && s.shieldOn && snap.foreground == cfg.pkg && Perms.granted(this, Perm.OVERLAY)) LockActivity.show(this, cfg.pkg)
            if (left in 1..WARN_AT_SEC && cfg.remind && s.remindOn && cfg.pkg !in s.warned) {
                app.store.update { it.copy(warned = it.warned + cfg.pkg) }
                notifyWarn(cfg.pkg, cfg.name, left)
            }
        }
    }

    private fun notifyWarn(pkg: String, name: String, leftSec: Int) {
        if (!Perms.granted(this, Perm.NOTIF)) return
        val open = PendingIntent.getActivity(
            this, pkg.hashCode(), Intent(this, MainActivity::class.java).putExtra(EXTRA_WARN_PKG, pkg).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(this, CH_ALERTS)
            .setSmallIcon(R.drawable.ic_stat).setContentTitle("Overtime")
            .setContentText("$name: ${fmtMin((leftSec + 59) / 60)} left today.")
            .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setContentIntent(open).build()
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(pkg.hashCode(), n)
    }

    companion object {
        const val EXTRA_WARN_PKG = "warn_pkg"
        private const val CH_WATCHER = "watcher"
        private const val CH_ALERTS = "alerts"

        fun ensureChannels(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CH_WATCHER, ctx.getString(R.string.channel_watcher), NotificationManager.IMPORTANCE_MIN))
            nm.createNotificationChannel(NotificationChannel(CH_ALERTS, ctx.getString(R.string.channel_alerts), NotificationManager.IMPORTANCE_HIGH))
        }

        fun start(ctx: Context) = ContextCompat.startForegroundService(ctx, Intent(ctx, WatcherService::class.java))
    }
}
