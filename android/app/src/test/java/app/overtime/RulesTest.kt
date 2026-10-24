package app.overtime

import app.overtime.core.Day
import app.overtime.core.fmtMin
import app.overtime.data.Card
import app.overtime.core.Blackjack
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RulesTest {
    private val tz = TimeZone.getTimeZone("UTC")
    private fun at(h: Int, d: Int = 22): Long = Calendar.getInstance(tz).apply { clear(); set(2026, Calendar.OCTOBER, d, h, 30) }.timeInMillis

    @Test fun formatsMinutes() {
        assertEquals("0m", fmtMin(0)); assertEquals("45m", fmtMin(45)); assertEquals("1h", fmtMin(60)); assertEquals("1h 36m", fmtMin(96)); assertEquals("0m", fmtMin(-5))
    }

    @Test fun dayRollsAtSixAm() {
        assertEquals("2026-10-22", Day.key(at(6), tz))   // 06:30 is already the new day
        assertEquals("2026-10-21", Day.key(at(5), tz))   // 05:30 still belongs to yesterday
        assertEquals(at(6) - 30 * 60_000, Day.start(at(6), tz))
        assertEquals(Day.start(at(6), tz) + 24 * 3_600_000, Day.next(at(6), tz))
    }

    @Test fun blackjackTotals() {
        fun c(vararg r: String) = r.map { Card(it, "♠") }
        assertEquals(21, Blackjack.total(c("A", "K")))
        assertEquals(12, Blackjack.total(c("A", "A")))          // one ace drops to 1
        assertEquals(20, Blackjack.total(c("A", "9")))
        assertEquals(17, Blackjack.total(c("A", "6")))          // soft 17
        assertEquals(16, Blackjack.total(c("A", "6", "9")))     // soft hand turns hard
        assertEquals(10, Blackjack.total(c("10", "?")))         // hidden card ignored
        assertEquals(26, Blackjack.total(c("K", "9", "7")))     // bust
    }

    // Scripted decks. Deal order: player, player, dealer, dealer, then draws in order.
    private fun engine(vararg r: String): Blackjack.Engine {
        val q = ArrayDeque(r.map { Card(it, "♠") })
        return Blackjack.Engine { q.removeFirst() }
    }

    @Test fun soloEngineRules() {
        engine("10", "6", "9", "7", "K").let { assertEquals("lose", it.hit(it.deal()).outcome) }        // 26 busts
        engine("10", "9", "10", "6", "K").let { assertEquals("win", it.stand(it.deal()).outcome) }      // dealer 16 hits and busts
        engine("10", "8", "9", "9").let { assertEquals("push", it.stand(it.deal()).outcome) }           // 18 v 18
        engine("10", "8", "10", "7").let { assertEquals("win", it.stand(it.deal()).outcome) }           // dealer stands on 17 (no draw available)
        engine("A", "K", "10", "6", "5").let { assertEquals("win", it.deal().outcome) }                 // natural auto-stands and beats a made 21
        engine("A", "K", "A", "Q").let { assertEquals("push", it.deal().outcome) }                      // two naturals push
    }
}
