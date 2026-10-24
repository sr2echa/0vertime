package app.overtime.enforce

import android.app.admin.DeviceAdminReceiver
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import app.overtime.OvertimeApp
import app.overtime.R

/** An active device admin blocks uninstall. Android lets users deactivate it from system settings; the warning below is the only guard. */
class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence = context.getString(R.string.admin_disable_warning)
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as OvertimeApp
        if (app.store.state.value.onboarded) ContextCompat.startForegroundService(context, Intent(context, WatcherService::class.java))
    }
}
