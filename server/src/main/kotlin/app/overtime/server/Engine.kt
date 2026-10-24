package app.overtime.server

import kotlinx.serialization.Serializable
import java.security.SecureRandom

@Serializable
data class Card(val r: String, val s: String)

val HIDDEN = Card("?", "")

enum class Outcome { win, lose, push }

/** Immutable hand state. `outcome != null` means settled (dealer fully played, or player busted). */
data class Round(val player: List<Card>, val dealer: List<Card>, val outcome: Outcome? = null) {
    val settled get() = outcome != null
}

/** Best blackjack total: aces count 11 while that doesn't bust. */
fun total(cards: List<Card>): Int {
    var sum = 0
    var aces = 0
    for (c in cards) when (c.r) {
        "A" -> { sum += 11; aces++ }
        "K", "Q", "J" -> sum += 10
        else -> sum += c.r.toInt()
    }
    while (sum > 21 && aces-- > 0) sum -= 10
    return sum
}

private fun isNatural(cards: List<Card>) = cards.size == 2 && total(cards) == 21

private val RANKS = listOf("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K")
private val SUITS = listOf("♠", "♥", "♦", "♣")
private val rng = SecureRandom()

/** Infinite deck: every draw is independent. */
fun randomCard() = Card(RANKS[rng.nextInt(RANKS.size)], SUITS[rng.nextInt(SUITS.size)])

/** Pure rules; card source injected so tests can script hands. */
class Engine(private val draw: () -> Card = ::randomCard) {
    fun deal(): Round {
        val r = Round(listOf(draw(), draw()), listOf(draw(), draw()))
        return if (isNatural(r.player)) stand(r) else r // first-two-card 21 auto-stands
    }

    fun hit(r: Round): Round {
        check(!r.settled)
        val p = r.player + draw()
        return Round(p, r.dealer, if (total(p) > 21) Outcome.lose else null)
    }

    fun stand(r: Round): Round {
        check(!r.settled)
        var d = r.dealer
        while (total(d) < 17) d = d + draw() // hits <17, stands on all 17s
        val pt = total(r.player)
        val dt = total(d)
        // A natural outranks a made 21 (and vice versa); two naturals push.
        val p = if (isNatural(r.player)) 22 else pt
        val dv = if (isNatural(d)) 22 else dt
        val out = when {
            dt > 21 || p > dv -> Outcome.win
            p < dv -> Outcome.lose
            else -> Outcome.push
        }
        return Round(r.player, d, out)
    }
}
