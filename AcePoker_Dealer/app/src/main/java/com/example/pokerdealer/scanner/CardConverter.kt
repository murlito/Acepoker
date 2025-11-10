package com.example.pokerdealer.scanner

import com.example.pokerdealer.engine.Card
import com.example.pokerdealer.engine.Rank
import com.example.pokerdealer.engine.Suit

object CardConverter {
    
    fun qrToCard(qrCode: String): Card? {
        if (qrCode.length < 2) return null
        
        val rank: Rank
        val suit: Suit
        
        if (qrCode.startsWith("10")) {
            rank = Rank.TEN
            if (qrCode.length < 3) return null
            suit = parseSuit(qrCode[2]) ?: return null
        } else {
            rank = parseRank(qrCode[0]) ?: return null
            suit = parseSuit(qrCode[1]) ?: return null
        }
        
        return Card(suit, rank)
    }
    
    fun cardToQR(card: Card): String {
        val rankStr = when (card.rank) {
            Rank.ACE -> "A"
            Rank.KING -> "K"
            Rank.QUEEN -> "Q"
            Rank.JACK -> "J"
            Rank.TEN -> "10"
            else -> card.rank.v.toString()
        }
        
        val suitChar = when (card.suit) {
            Suit.SPADES -> 'S'
            Suit.HEARTS -> 'H'
            Suit.DIAMONDS -> 'D'
            Suit.CLUBS -> 'C'
        }
        
        return "$rankStr$suitChar"
    }
    
    private fun parseRank(ch: Char): Rank? {
        return when (ch.uppercaseChar()) {
            'A' -> Rank.ACE
            'K' -> Rank.KING
            'Q' -> Rank.QUEEN
            'J' -> Rank.JACK
            'T' -> Rank.TEN
            '2' -> Rank.TWO
            '3' -> Rank.THREE
            '4' -> Rank.FOUR
            '5' -> Rank.FIVE
            '6' -> Rank.SIX
            '7' -> Rank.SEVEN
            '8' -> Rank.EIGHT
            '9' -> Rank.NINE
            else -> null
        }
    }
    
    private fun parseSuit(ch: Char): Suit? {
        return when (ch.uppercaseChar()) {
            'S' -> Suit.SPADES
            'H' -> Suit.HEARTS
            'D' -> Suit.DIAMONDS
            'C' -> Suit.CLUBS
            else -> null
        }
    }
}
