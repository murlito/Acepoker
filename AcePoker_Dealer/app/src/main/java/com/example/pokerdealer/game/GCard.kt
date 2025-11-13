package com.example.pokerdealer.game

enum class GSuit { CLUBS, DIAMONDS, HEARTS, SPADES }

enum class GRank(val v: Int) {
    TWO(2), THREE(3), FOUR(4), FIVE(5), SIX(6), SEVEN(7),
    EIGHT(8), NINE(9), TEN(10), JACK(11), QUEEN(12), KING(13), ACE(14)
}

data class GCard(val rank: GRank, val suit: GSuit) {
    fun short(): String {
        val r = when (rank) {
            GRank.TEN -> "t"
            GRank.JACK -> "j"
            GRank.QUEEN -> "q"
            GRank.KING -> "k"
            GRank.ACE -> "a"
            else -> rank.v.toString()
        }
        val s = when (suit) {
            GSuit.SPADES -> "s"
            GSuit.HEARTS -> "h"
            GSuit.DIAMONDS -> "d"
            GSuit.CLUBS -> "c"
        }
        return r + s
    }
    
    fun resName(): String {
        val r = when (rank) {
            GRank.TWO -> "2"; GRank.THREE -> "3"; GRank.FOUR -> "4"; GRank.FIVE -> "5"
            GRank.SIX -> "6"; GRank.SEVEN -> "7"; GRank.EIGHT -> "8"; GRank.NINE -> "9"
            GRank.TEN -> "10"; GRank.JACK -> "jack"; GRank.QUEEN -> "queen"
            GRank.KING -> "king"; GRank.ACE -> "ace"
        }
        val s = when (suit) {
            GSuit.SPADES -> "spades"
            GSuit.HEARTS -> "hearts"
            GSuit.DIAMONDS -> "diamonds"
            GSuit.CLUBS -> "clubs"
        }
        return "card_${r}_${s}"
    }
    
    override fun toString() = short()
}
