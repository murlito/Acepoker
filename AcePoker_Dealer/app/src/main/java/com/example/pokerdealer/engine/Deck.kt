package com.example.pokerdealer.engine

class Deck {
    private val cards = mutableListOf<Card>()

    init {
        reset()
    }

    fun reset() {
        cards.clear()
        for (suit in Suit.values()) {
            for (rank in Rank.values()) {
                cards.add(Card(suit, rank))
            }
        }
        cards.shuffle()
    }

    fun draw(): Card = cards.removeAt(0)
    fun size() = cards.size
    
    fun remove(card: Card): Boolean {
        return cards.remove(card)
    }
}
