package com.example.pokerdealer.sync

data class Card(val suit: String, val rank: String) {
    override fun toString() = rank + suit
}

class Deck {
    private val cards = mutableListOf<Card>()

    init {
        val suits = listOf("C", "D", "H", "S") // Clubs, Diamonds, Hearts, Spades
        val ranks = listOf("2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K", "A")
        for (suit in suits) {
            for (rank in ranks) {
                cards.add(Card(suit, rank))
            }
        }
    }

    fun shuffle() {
        cards.shuffle()
    }

    fun deal(count: Int): List<Card> {
        require(count <= cards.size) { "Not enough cards in the deck to deal." }
        return List(count) { cards.removeFirst() }
    }
}