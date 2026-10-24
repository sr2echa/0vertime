package app.overtime.core

import app.overtime.data.Card
import java.security.SecureRandom

/** Rules identical to the server engine (docs/api/contract.md), so solo hands on the phone and pool hands behave the same. */
object Blackjack {
    class Round(val player: List<Card>, val dealer: List<Card>, val outcome: String? = null)

    private val RANKS = listOf("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K")
    private val SUITS = listOf("♠", "♥", "♦", "♣")
    private val rng = SecureRandom()

    /** Infinite deck: every draw is independent. */
    fun randomCard() = Card(RANKS[rng.nextInt(RANKS.size)], SUITS[rng.nextInt(SUITS.size)])

    /** Best total, aces 11 while that doesn't bust. A hidden card ("?") counts as nothing. */
    fun total(cards: List<Card>): Int {
        var sum = 0; var aces = 0
        for (c in cards) when (c.r) {
            "?", "" -> {}
            "A" -> { sum += 11; aces++ }
            "K", "Q", "J" -> sum += 10
            else -> sum += c.r.toIntOrNull() ?: 0
        }
        while (sum > 21 && aces-- > 0) sum -= 10
        return sum
    }

    private fun natural(cards: List<Card>) = cards.size == 2 && total(cards) == 21

    class Engine(private val draw: () -> Card = ::randomCard) {
        fun deal(): Round {
            val r = Round(listOf(draw(), draw()), listOf(draw(), draw()))
            return if (natural(r.player)) stand(r) else r // first-two-card 21 auto-stands
        }

        fun hit(r: Round): Round {
            val p = r.player + draw()
            return Round(p, r.dealer, if (total(p) > 21) "lose" else null)
        }

        fun stand(r: Round): Round {
            var d = r.dealer
            while (total(d) < 17) d = d + draw() // hits below 17, stands on all 17s
            // A natural outranks a made 21 (and vice versa); two naturals push. No 3:2 payout.
            val p = if (natural(r.player)) 22 else total(r.player)
            val dv = if (natural(d)) 22 else total(d)
            val out = when {
                total(d) > 21 || p > dv -> "win"
                p < dv -> "lose"
                else -> "push"
            }
            return Round(r.player, d, out)
        }
    }
}
