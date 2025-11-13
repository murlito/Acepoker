package com.example.pokerdealer.engine

enum class Suit(val s: Char) {
    SPADES('S'),
    HEARTS('H'),
    DIAMONDS('D'),
    CLUBS('C');
    override fun toString() = s.toString()
}

enum class Rank(val v: Int, val s: Char) {
    TWO(2, '2'),
    THREE(3, '3'),
    FOUR(4, '4'),
    FIVE(5, '5'),
    SIX(6, '6'),
    SEVEN(7, '7'),
    EIGHT(8, '8'),
    NINE(9, '9'),
    TEN(10, 'T'),
    JACK(11, 'J'),
    QUEEN(12, 'Q'),
    KING(13, 'K'),
    ACE(14, 'A');
    override fun toString() = s.toString()
}

data class Card(val suit: Suit, val rank: Rank) : Comparable<Card> {
    override fun compareTo(other: Card) = rank.v.compareTo(other.rank.v)
    override fun toString() = "$suit${rank}" // -> "S5", "HQ", etc.
    
    companion object {
        fun fromCode(code: String): Card? {
            if (code.length < 2) return null
            
            val suitChar = code.last().toUpperCase()
            val suit = when (suitChar) {
                'S' -> Suit.SPADES
                'H' -> Suit.HEARTS
                'D' -> Suit.DIAMONDS
                'C' -> Suit.CLUBS
                else -> return null
            }
            
            val rankStr = code.dropLast(1).toUpperCase()
            val rank = when (rankStr) {
                "A" -> Rank.ACE
                "K" -> Rank.KING
                "Q" -> Rank.QUEEN
                "J" -> Rank.JACK
                "10" -> Rank.TEN
                "9" -> Rank.NINE
                "8" -> Rank.EIGHT
                "7" -> Rank.SEVEN
                "6" -> Rank.SIX
                "5" -> Rank.FIVE
                "4" -> Rank.FOUR
                "3" -> Rank.THREE
                "2" -> Rank.TWO
                else -> return null
            }
            
            return Card(suit, rank)
        }
    }
}
