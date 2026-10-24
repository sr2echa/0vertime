package app.overtime.data

import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telecom.TelecomManager

class Candidate(val pkg: String, val name: String, val defaultOn: Boolean)

/** Which apps can be limited, and which must never lock. */
object Catalog {
    private val essentialPkgs = setOf(
        "com.google.android.dialer", "com.android.dialer", "com.android.phone", "com.android.server.telecom",
        "com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging",
        "com.google.android.apps.maps", "com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "net.one97.paytm",
        "com.google.android.apps.authenticator2", "com.google.android.apps.fitness", "com.google.android.apps.healthdata",
        "com.samsung.android.shealth", "com.android.emergency", "com.android.settings", "com.android.systemui",
    )

    // Apps people usually want limited; preselected when installed.
    private val distracting = listOf(
        "com.instagram.android", "com.zhiliaofeng.tt", "com.zhiliaoapp.musically", "com.google.android.youtube",
        "com.twitter.android", "com.reddit.frontpage", "com.snapchat.android", "com.netflix.mediaclient",
        "com.facebook.katana", "com.android.chrome",
    )

    private val initials = mapOf(
        "instagram" to "Ig", "tiktok" to "Tt", "youtube" to "Yt", "x" to "X", "reddit" to "Rd",
        "snapchat" to "Sc", "netflix" to "Nf", "chrome" to "Ch", "safari" to "Sa",
    )

    fun initialsOf(name: String): String =
        initials[name.lowercase()] ?: name.trim().take(2).let { it.take(1).uppercase() + it.drop(1).lowercase() }

    fun isEssential(ctx: Context, pkg: String): Boolean {
        if (pkg == ctx.packageName || pkg in essentialPkgs || "bank" in pkg.lowercase()) return true
        val dialer = (ctx.getSystemService(Context.TELECOM_SERVICE) as TelecomManager).defaultDialerPackage
        return pkg == dialer || pkg == Telephony.Sms.getDefaultSmsPackage(ctx)
    }

    /** Launchable apps worth offering, distracting ones first. Names come from the OS, never hard-coded. */
    fun candidates(ctx: Context): List<Candidate> {
        val pm = ctx.packageManager
        val launch = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        return launch.map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
            .filter { !isEssential(ctx, it.first) }
            .map { (p, n) -> Candidate(p, n, p in distracting) }
            .sortedWith(compareByDescending<Candidate> { it.defaultOn }.thenBy { it.name.lowercase() })
    }

    fun labelOf(ctx: Context, pkg: String): String = runCatching {
        ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)
}
