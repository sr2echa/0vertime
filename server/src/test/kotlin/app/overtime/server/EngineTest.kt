package app.overtime.server

import kotlin.test.Test
import kotlin.test.assertEquals

fun cards(vararg r: String) = r.map { Card(it, "♠") }

/** Engine whose draws are scripted: player1, player2, dealer1, dealer2, then hits in order. */
fun scripted(vararg r: String): Engine {
    val q = ArrayDeque(cards(*r))
    return Engine { q.removeFirst() }
}

class EngineTest {
    @Test fun softAce() {
        assertEquals(17, total(cards("A", "6")))
        assertEquals(12, total(cards("A", "A")))
        assertEquals(21, total(cards("A", "6", "4"))) // soft 17 + 4 -> 21 with ace as 11
        assertEquals(12, total(cards("A", "6", "5"))) // ace drops to 1
        assertEquals(21, total(cards("A", "K")))
    }

    @Test fun bust() {
        val e = scripted("10", "6", "9", "8", "K")
        val r = e.hit(e.deal())
        assertEquals(Outcome.lose, r.outcome)
        assertEquals(26, total(r.player))
    }

    @Test fun dealerStandsOnAll17() {
        val e = scripted("10", "8", "10", "7") // dealer 17, no draw (queue would throw if drawn)
        val r = e.stand(e.deal())
        assertEquals(2, r.dealer.size)
        assertEquals(Outcome.win, r.outcome)
    }

    @Test fun dealerStandsOnSoft17() {
        val e = scripted("10", "8", "A", "6")
        assertEquals(2, e.stand(e.deal()).dealer.size)
    }

    @Test fun dealerHitsBelow17AndCanBust() {
        val e = scripted("10", "8", "10", "6", "9")
        val r = e.stand(e.deal())
        assertEquals(3, r.dealer.size)
        assertEquals(Outcome.win, r.outcome) // dealer 25
    }

    @Test fun push() {
        val e = scripted("10", "8", "9", "9")
        assertEquals(Outcome.push, e.stand(e.deal()).outcome)
    }

    @Test fun naturalAutoStands() {
        val e = scripted("A", "K", "10", "6", "5") // dealer 16 draws a 5 -> 21 (not natural)
        val r = e.deal()
        assertEquals(true, r.settled)
        assertEquals(Outcome.win, r.outcome) // natural outranks a made 21, no bonus modelled
        val e2 = scripted("A", "K", "A", "Q")
        assertEquals(Outcome.push, e2.deal().outcome) // two naturals push
    }
}
