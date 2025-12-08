package com.example.pokerdealer.engine

import android.util.Log

enum class HandRank(val value: Int, val displayName: String) {
    HIGH_CARD(1, "High Card"),
    ONE_PAIR(2, "Pair"),
    TWO_PAIR(3, "Two Pair"),
    THREE_OF_A_KIND(4, "Three of a Kind"),
    STRAIGHT(5, "Straight"),
    FLUSH(6, "Flush"),
    FULL_HOUSE(7, "Full House"),
    FOUR_OF_A_KIND(8, "Four of a Kind"),
    STRAIGHT_FLUSH(9, "Straight Flush"),
    ROYAL_FLUSH(10, "Royal Flush")
}

data class HandResult(
    val rank: HandRank,
    val primaryValue: Int,
    val kickers: List<Int>,
    val bestCards: List<Card>,
    val description: String
) : Comparable<HandResult> {
    
    override fun compareTo(other: HandResult): Int {
        if (this.rank.value != other.rank.value) {
            return this.rank.value.compareTo(other.rank.value)
        }
        if (this.primaryValue != other.primaryValue) {
            return this.primaryValue.compareTo(other.primaryValue)
        }
        for (i in kickers.indices) {
            if (i >= other.kickers.size) return 1
            if (kickers[i] != other.kickers[i]) {
                return kickers[i].compareTo(other.kickers[i])
            }
        }
        return 0
    }
}

object HandEvaluator {
    private const val TAG = "HandEvaluator"
    
    fun parseNetworkCard(code: String): Card? {
        if (code.length < 2) return null
        val lowerCode = code.lowercase().trim()
        
        // Пробуем формат "s2" (масть+ранг)
        var result = tryParseSuitFirst(lowerCode)
        if (result != null) return result
        
        // Пробуем формат "2s" (ранг+масть)
        result = tryParseRankFirst(lowerCode)
        if (result != null) return result
        
        Log.w(TAG, "Cannot parse card code: $code")
        return null
    }
    
    private fun tryParseSuitFirst(code: String): Card? {
        val suitChar = code[0]
        val suit = parseSuit(suitChar) ?: return null
        val rankStr = code.substring(1)
        val rank = parseRank(rankStr) ?: return null
        return Card(suit, rank)
    }
    
    private fun tryParseRankFirst(code: String): Card? {
        val suitChar = code.last()
        val suit = parseSuit(suitChar) ?: return null
        val rankStr = code.dropLast(1)
        val rank = parseRank(rankStr) ?: return null
        return Card(suit, rank)
    }
    
    private fun parseSuit(c: Char): Suit? = when (c) {
        's' -> Suit.SPADES
        'h' -> Suit.HEARTS
        'd' -> Suit.DIAMONDS
        'c' -> Suit.CLUBS
        else -> null
    }
    
    private fun parseRank(s: String): Rank? = when (s) {
        "a" -> Rank.ACE
        "k" -> Rank.KING
        "q" -> Rank.QUEEN
        "j" -> Rank.JACK
        "t", "10" -> Rank.TEN
        "9" -> Rank.NINE
        "8" -> Rank.EIGHT
        "7" -> Rank.SEVEN
        "6" -> Rank.SIX
        "5" -> Rank.FIVE
        "4" -> Rank.FOUR
        "3" -> Rank.THREE
        "2" -> Rank.TWO
        else -> null
    }
    
    fun evaluate(holeCards: List<String>, boardCards: List<String>): HandResult? {
        val allCards = mutableListOf<Card>()
        
        for (code in holeCards) {
            val card = parseNetworkCard(code)
            if (card == null) {
                Log.w(TAG, "Failed to parse hole card: $code")
                return null
            }
            allCards.add(card)
        }
        
        for (code in boardCards) {
            val card = parseNetworkCard(code)
            if (card == null) {
                Log.w(TAG, "Failed to parse board card: $code")
                return null
            }
            allCards.add(card)
        }
        
        if (allCards.size < 5) {
            Log.w(TAG, "Not enough cards: ${allCards.size}")
            return null
        }
        
        return findBestHand(allCards)
    }
    
    private fun findBestHand(cards: List<Card>): HandResult {
        val allCombinations = generateCombinations(cards, 5)
        var bestResult: HandResult? = null
        
        for (combo in allCombinations) {
            val result = evaluateFiveCards(combo)
            if (bestResult == null || result > bestResult) {
                bestResult = result
            }
        }
        
        return bestResult ?: evaluateFiveCards(cards.take(5))
    }
    
    private fun generateCombinations(cards: List<Card>, k: Int): List<List<Card>> {
        val result = mutableListOf<List<Card>>()
        generateCombinationsHelper(cards, k, 0, mutableListOf(), result)
        return result
    }
    
    private fun generateCombinationsHelper(
        cards: List<Card>,
        k: Int,
        start: Int,
        current: MutableList<Card>,
        result: MutableList<List<Card>>
    ) {
        if (current.size == k) {
            result.add(current.toList())
            return
        }
        for (i in start until cards.size) {
            current.add(cards[i])
            generateCombinationsHelper(cards, k, i + 1, current, result)
            current.removeAt(current.size - 1)
        }
    }
    
    private fun evaluateFiveCards(cards: List<Card>): HandResult {
        val sortedCards = cards.sortedByDescending { it.rank.v }
        val ranks = sortedCards.map { it.rank.v }
        val suits = sortedCards.map { it.suit }
        
        val isFlush = suits.distinct().size == 1
        val isStraight = checkStraight(ranks)
        val isWheelStraight = checkWheelStraight(ranks)
        
        val rankCounts = ranks.groupingBy { it }.eachCount()
        val countValues = rankCounts.values.sortedDescending()
        
        if (isFlush && (isStraight || isWheelStraight)) {
            val highCard = ranks.first()
            return if (highCard == 14 && ranks[1] == 13) {
                HandResult(HandRank.ROYAL_FLUSH, 14, emptyList(), sortedCards, "Royal Flush")
            } else {
                val straightHigh = if (isWheelStraight) 5 else highCard
                HandResult(HandRank.STRAIGHT_FLUSH, straightHigh, emptyList(), sortedCards, "Straight Flush, ${rankName(straightHigh)} high")
            }
        }
        
        if (countValues == listOf(4, 1)) {
            val quadRank = rankCounts.entries.first { it.value == 4 }.key
            val kicker = rankCounts.entries.first { it.value == 1 }.key
            return HandResult(HandRank.FOUR_OF_A_KIND, quadRank, listOf(kicker), sortedCards, "Four of a Kind, ${rankName(quadRank)}s")
        }
        
        if (countValues == listOf(3, 2)) {
            val tripRank = rankCounts.entries.first { it.value == 3 }.key
            val pairRank = rankCounts.entries.first { it.value == 2 }.key
            return HandResult(HandRank.FULL_HOUSE, tripRank, listOf(pairRank), sortedCards, "Full House, ${rankName(tripRank)}s full of ${rankName(pairRank)}s")
        }
        
        if (isFlush) {
            return HandResult(HandRank.FLUSH, ranks.first(), ranks.drop(1), sortedCards, "Flush, ${rankName(ranks.first())} high")
        }
        
        if (isStraight || isWheelStraight) {
            val straightHigh = if (isWheelStraight) 5 else ranks.first()
            return HandResult(HandRank.STRAIGHT, straightHigh, emptyList(), sortedCards, "Straight, ${rankName(straightHigh)} high")
        }
        
        if (countValues == listOf(3, 1, 1)) {
            val tripRank = rankCounts.entries.first { it.value == 3 }.key
            val kickers = rankCounts.entries.filter { it.value == 1 }.map { it.key }.sortedDescending()
            return HandResult(HandRank.THREE_OF_A_KIND, tripRank, kickers, sortedCards, "Three of a Kind, ${rankName(tripRank)}s")
        }
        
        if (countValues == listOf(2, 2, 1)) {
            val pairs = rankCounts.entries.filter { it.value == 2 }.map { it.key }.sortedDescending()
            val kicker = rankCounts.entries.first { it.value == 1 }.key
            return HandResult(HandRank.TWO_PAIR, pairs[0], listOf(pairs[1], kicker), sortedCards, "Two Pair, ${rankName(pairs[0])}s and ${rankName(pairs[1])}s")
        }
        
        if (countValues == listOf(2, 1, 1, 1)) {
            val pairRank = rankCounts.entries.first { it.value == 2 }.key
            val kickers = rankCounts.entries.filter { it.value == 1 }.map { it.key }.sortedDescending()
            return HandResult(HandRank.ONE_PAIR, pairRank, kickers, sortedCards, "Pair of ${rankName(pairRank)}s")
        }
        
        return HandResult(HandRank.HIGH_CARD, ranks.first(), ranks.drop(1), sortedCards, "${rankName(ranks.first())} high")
    }
    
    private fun checkStraight(ranks: List<Int>): Boolean {
        val sortedRanks = ranks.distinct().sortedDescending()
        if (sortedRanks.size < 5) return false
        
        for (i in 0 until sortedRanks.size - 4) {
            if (sortedRanks[i] - sortedRanks[i + 4] == 4) {
                return true
            }
        }
        return false
    }
    
    private fun checkWheelStraight(ranks: List<Int>): Boolean {
        val sortedRanks = ranks.distinct().sorted()
        return sortedRanks.containsAll(listOf(2, 3, 4, 5, 14))
    }
    
    private fun rankName(value: Int): String {
        return when (value) {
            14 -> "Ace"
            13 -> "King"
            12 -> "Queen"
            11 -> "Jack"
            10 -> "Ten"
            9 -> "Nine"
            8 -> "Eight"
            7 -> "Seven"
            6 -> "Six"
            5 -> "Five"
            4 -> "Four"
            3 -> "Three"
            2 -> "Two"
            else -> value.toString()
        }
    }
    
    data class ShowdownResult(
        val seat: Int,
        val playerName: String,
        val handResult: HandResult,
        val isWinner: Boolean
    )
    
    fun determineWinners(
        players: List<ShowdownPlayer>,
        board: List<String>
    ): List<ShowdownResult> {
        val results = mutableListOf<ShowdownResult>()
        
        for (player in players) {
            val handResult = evaluate(player.cards, board)
            if (handResult != null) {
                results.add(ShowdownResult(
                    seat = player.seat,
                    playerName = player.name,
                    handResult = handResult,
                    isWinner = false
                ))
            }
        }
        
        if (results.isEmpty()) return emptyList()
        
        val bestHand = results.maxByOrNull { it.handResult }?.handResult
        
        return results.map { result ->
            result.copy(isWinner = result.handResult.compareTo(bestHand!!) == 0)
        }.sortedByDescending { it.handResult }
    }
    
    data class ShowdownPlayer(
        val seat: Int,
        val name: String,
        val cards: List<String>
    )
}
