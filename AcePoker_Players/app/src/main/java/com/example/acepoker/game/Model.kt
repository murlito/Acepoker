package com.example.acepoker.game

import kotlin.random.Random

enum class Suit { CLUBS, DIAMONDS, HEARTS, SPADES }
enum class Rank(val v: Int) {
    TWO(2), THREE(3), FOUR(4), FIVE(5), SIX(6), SEVEN(7),
    EIGHT(8), NINE(9), TEN(10), JACK(11), QUEEN(12), KING(13), ACE(14)
}
data class GCard(val rank: Rank, val suit: Suit) {
    fun short(): String {
        val r = when (rank) {
            Rank.TEN -> "t"
            Rank.JACK -> "j"
            Rank.QUEEN -> "q"
            Rank.KING -> "k"
            Rank.ACE -> "a"
            else -> rank.v.toString()
        }
        val s = when (suit) {
            Suit.SPADES -> "s"
            Suit.HEARTS -> "h"
            Suit.DIAMONDS -> "d"
            Suit.CLUBS -> "c"
        }
        return r + s
    }
    fun resName(): String {
        val r = when (rank) {
            Rank.TWO -> "2"; Rank.THREE -> "3"; Rank.FOUR -> "4"; Rank.FIVE -> "5"
            Rank.SIX -> "6"; Rank.SEVEN -> "7"; Rank.EIGHT -> "8"; Rank.NINE -> "9"
            Rank.TEN -> "10"; Rank.JACK -> "jack"; Rank.QUEEN -> "queen"
            Rank.KING -> "king"; Rank.ACE -> "ace"
        }
        val s = when (suit) {
            Suit.SPADES -> "spades"
            Suit.HEARTS -> "hearts"
            Suit.DIAMONDS -> "diamonds"
            Suit.CLUBS -> "clubs"
        }
        return "card_${r}_${s}"
    }
    override fun toString() = short()
}

class Deck {
    private val cards = ArrayList<GCard>(52)
    init { reset() }
    fun reset() {
        cards.clear()
        for (s in Suit.values())
            for (r in Rank.values())
                cards.add(GCard(r, s))
    }
    fun shuffle(seed: Long = System.currentTimeMillis()) { cards.shuffle(Random(seed)) }
    fun draw(): GCard = cards.removeLast()
}

data class Player(
    val seatIndex: Int,
    val name: String,
    var stack: Int,
    val isHuman: Boolean
) {
    val hole = arrayListOf<GCard>()
    var folded = false
    var allIn = false
    var betThisStreet = 0
    fun canAct() = !folded && !allIn && stack > 0
    fun pay(amount: Int): Int {
        val p = amount.coerceAtMost(stack)
        stack -= p
        betThisStreet += p
        if (stack == 0) allIn = true
        return p
    }
    fun resetForStreet() { betThisStreet = 0 }
    fun resetForHand() {
        hole.clear(); folded = false; allIn = false; betThisStreet = 0
    }
}

enum class Street { PREFLOP, FLOP, TURN, RIVER, SHOWDOWN }
