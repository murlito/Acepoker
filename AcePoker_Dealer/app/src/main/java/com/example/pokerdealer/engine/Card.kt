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
}