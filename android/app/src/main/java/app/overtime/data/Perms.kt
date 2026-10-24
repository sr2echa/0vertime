package app.overtime.data

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import app.overtime.enforce.AdminReceiver

enum class Perm { USAGE, OVERLAY, ADMIN, NOTIF }

object Perms {
    val required = listOf(Perm.USAGE, Perm.OVERLAY, Perm.ADMIN)

    fun granted(ctx: Context, p: Perm): Boolean = when (p) {
        Perm.USAGE -> hasUsageAccess(ctx)
        Perm.OVERLAY -> Settings.canDrawOverlays(ctx)
        Perm.ADMIN -> (ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager).isAdminActive(admin(ctx))
        Perm.NOTIF -> NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    fun admin(ctx: Context) = ComponentName(ctx, AdminReceiver::class.java)

    /** Intent that opens the system screen for this permission. NOTIF on 33+ uses the runtime prompt instead. */
    fun intent(ctx: Context, p: Perm): Intent = when (p) {
        Perm.USAGE -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
        Perm.OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
        Perm.ADMIN -> Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin(ctx))
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Overtime will be able to stop itself from being uninstalled while limits are on.")
        Perm.NOTIF -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
    }

}
