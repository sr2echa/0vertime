package app.overtime

import android.app.Application
import app.overtime.core.Day
import app.overtime.data.Api
import app.overtime.data.DayStat
import app.overtime.data.Store
import app.overtime.data.UsageReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Process-wide singletons, shared by the UI and the watcher service. */
class OvertimeApp : Application() {
    lateinit var store: Store; private set
    lateinit var usage: UsageReader; private set
    lateinit var api: Api; private set
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        store = Store(this); usage = UsageReader(this); api = Api(store)
    }

    /**
     * Rolls the per-day state at 06:00: stores yesterday's stats, wipes adjustments, hands and warnings.
     * Safe to call from anywhere, any time; a missed reset (device off) heals on the next call.
     */
    @Synchronized
    fun closeDayIfNeeded() {
        val s = store.state.value
        val today = Day.key()
        if (s.dayKey == today) return
        if (s.dayKey.isNotEmpty() && s.onboarded) {
            val dayStart = Day.start(); val prevStart = Day.start(dayStart - 1)
            val used = runCatching { usage.secondsBetween(prevStart, dayStart) }.getOrDefault(emptyMap())
            val on = s.apps.filter { it.on && it.appliesToday(prevStart + 1) }
            val saved = on.sumOf { maxOf(0, s.effLimit(it) - (used[it.pkg] ?: 0) / 60) }
            val under = on.all { (used[it.pkg] ?: 0) / 60 <= s.effLimit(it) }
            val stat = DayStat(used = on.sumOf { (used[it.pkg] ?: 0) / 60 }, saved = saved, net = s.history.sumOf { it.n }, under = under)
            store.update { it.copy(stats = (it.stats + (s.dayKey to stat)).toList().takeLast(14).toMap()) }
            if (s.token != null) scope.launch { runCatching { api.reportDay(s.dayKey, stat.used, stat.saved, stat.under) } }
        }
        store.update { it.copy(dayKey = today, cap = it.capNext ?: it.cap, capNext = null, localHand = null, adjust = emptyMap(), hands = 0, history = emptyList(), warned = emptySet(), debugUsedSec = emptyMap()) }
    }
}
