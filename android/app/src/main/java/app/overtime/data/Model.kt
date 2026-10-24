package app.overtime.data

import app.overtime.core.Day
import kotlinx.serialization.Serializable
import java.util.Calendar

@Serializable
data class AppCfg(
    val pkg: String,
    val name: String,
    val limit: Int,
    val on: Boolean,
    val lock: Boolean = true,
    val remind: Boolean = true,
    val days: String = "Every day",
) {
    /** "Applies on" setting evaluated for the current 06:00 day. */
    fun appliesToday(now: Long = System.currentTimeMillis()): Boolean {
        val dow = Calendar.getInstance().apply { timeInMillis = Day.start(now) }.get(Calendar.DAY_OF_WEEK)
        val weekend = dow == Calendar.SATURDAY || dow == Calendar.SUNDAY
        return when (days) { "Weekdays" -> !weekend; "Weekends" -> weekend; else -> true }
    }
}

@Serializable data class HandRow(val text: String, val value: String, val n: Int)

/** A solo hand in progress, kept on disk so closing the app can't dodge a bad hand. Dealer cards are the real ones. */
@Serializable data class LocalHand(val appId: String, val stake: Int, val player: List<Card>, val dealer: List<Card>, val startedAt: Long)

@Serializable data class DayStat(val used: Int = 0, val saved: Int = 0, val net: Int = 0, val under: Boolean = true)

@Serializable
data class State(
    val onboarded: Boolean = false,
    val defLimit: Int = 45,
    val apps: List<AppCfg> = emptyList(),
    val dark: Boolean = true,
    val accent: String = "champagne",
    // account (Play only)
    @kotlinx.serialization.Transient val token: String? = null, // persisted by Store's keystore vault, not in this JSON
    val handle: String = "",
    val email: String = "",
    // play rules live on the phone; the server only applies them to pool hands
    val cap: Int = 3,
    val capNext: Int? = null, // a raised cap waits for the next 06:00
    val introSeen: Boolean = false,
    val localHand: LocalHand? = null,
    val coolUntil: Long = 0,
    val coolLabel: String = "",
    // settings toggles
    val remindOn: Boolean = true,
    val shieldOn: Boolean = true,
    val confirmAll: Boolean = true,
    // per 06:00-day state, wiped by closeDay
    val dayKey: String = "",
    val adjust: Map<String, Int> = emptyMap(),
    val hands: Int = 0,
    val history: List<HandRow> = emptyList(),
    val warned: Set<String> = emptySet(),
    val debugUsedSec: Map<String, Int> = emptyMap(),
    // history
    val stats: Map<String, DayStat> = emptyMap(),
) {
    fun effLimit(a: AppCfg) = (a.limit + (adjust[a.pkg] ?: 0)).coerceAtLeast(0)
}
