package com.example.acepoker.scanner

import com.example.acepoker.game.GCard
import com.example.acepoker.game.Rank
import com.example.acepoker.game.Suit

object CardConverter {
    
    fun qrToCard(qrCode: String): GCard? {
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
        
        return GCard(rank, suit)
    }
    
    fun cardToQR(card: GCard): String {
        val rankChar = when (card.rank) {
            Rank.ACE -> 'A'
            Rank.KING -> 'K'
            Rank.QUEEN -> 'Q'
            Rank.JACK -> 'J'
            Rank.TEN -> 'T'
            else -> card.rank.v.toString()[0]
        }
        
        val suitChar = when (card.suit) {
            Suit.SPADES -> 'S'
            Suit.HEARTS -> 'H'
            Suit.DIAMONDS -> 'D'
            Suit.CLUBS -> 'C'
        }
        
        return "$rankChar$suitChar"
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
