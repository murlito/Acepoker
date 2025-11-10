package com.example.acepoker.game

/** Простая и быстрая оценка 7-карточной руки (категория + кикеры). */
enum class Category(val v: Int) {
    HIGH(0), PAIR(1), TWO_PAIR(2), TRIPS(3), STRAIGHT(4),
    FLUSH(5), FULL_HOUSE(6), QUADS(7), STRAIGHT_FLUSH(8)
}

data class HandRank(val cat: Category, val ranks: List<Int>) : Comparable<HandRank> {
    override fun compareTo(other: HandRank): Int {
        if (cat.v != other.cat.v) return cat.v.compareTo(other.cat.v)
        for (i in ranks.indices) {
            val a = ranks.getOrElse(i) { 0 }
            val b = other.ranks.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }
}

object HandEvaluator {
    fun bestOf(seven: List<GCard>): HandRank {
        val byRank = IntArray(15) // 2..14
        val bySuit = HashMap<Suit, MutableList<Int>>()
        for (c in seven) {
            byRank[c.rank.v]++
            bySuit.getOrPut(c.suit){ mutableListOf() }.add(c.rank.v)
        }

        fun straightBest(vals: Set<Int>): Int {
            val s = vals.toMutableSet()
            if (14 in s) s.add(1) // wheel
            var best = 0
            var run = 0
            var prev = -10
            for (v in (1..14)) {
                if (v in s) {
                    run = if (v == prev + 1) run + 1 else 1
                    if (run >= 5) best = v
                    prev = v
                }
            }
            return best // верхняя карта стрита (5..14), 0 = нет
        }

        // STRAIGHT FLUSH
        var sf = 0
        for ((_, lst) in bySuit) {
            if (lst.size >= 5) {
                sf = maxOf(sf, straightBest(lst.toSet()))
            }
        }
        if (sf > 0) return HandRank(Category.STRAIGHT_FLUSH, listOf(sf))

        // QUADS / FULL HOUSE / TRIPS / PAIRS
        val quads = mutableListOf<Int>()
        val trips = mutableListOf<Int>()
        val pairs = mutableListOf<Int>()
        val singles = mutableListOf<Int>()
        for (v in 14 downTo 2) {
            when (byRank[v]) {
                4 -> quads.add(v)
                3 -> trips.add(v)
                2 -> pairs.add(v)
                1 -> singles.add(v)
            }
        }
        if (quads.isNotEmpty()) {
            val kicker = (singles + pairs + trips).maxOrNull() ?: 0
            return HandRank(Category.QUADS, listOf(quads.first(), kicker))
        }
        if (trips.isNotEmpty() && (pairs.isNotEmpty() || trips.size >= 2)) {
            val t = trips.first()
            val p = if (pairs.isNotEmpty()) pairs.first() else trips[1]
            return HandRank(Category.FULL_HOUSE, listOf(t, p))
        }

        // FLUSH
        for ((_, lst) in bySuit) {
            if (lst.size >= 5) {
                val top5 = lst.sortedDescending().take(5)
                return HandRank(Category.FLUSH, top5)
            }
        }

        // STRAIGHT
        val st = straightBest((2..14).filter { byRank[it] > 0 }.toSet())
        if (st > 0) return HandRank(Category.STRAIGHT, listOf(st))

        // TRIPS / TWO PAIR / PAIR / HIGH
        if (trips.isNotEmpty()) {
            val kick = (singles + pairs).sortedDescending().take(2)
            return HandRank(Category.TRIPS, listOf(trips.first()) + kick)
        }
        if (pairs.size >= 2) {
            val k = (singles).maxOrNull() ?: 0
            return HandRank(Category.TWO_PAIR, listOf(pairs[0], pairs[1], k))
        }
        if (pairs.size == 1) {
            val kick = singles.take(3)
            return HandRank(Category.PAIR, listOf(pairs[0]) + kick)
        }
        return HandRank(Category.HIGH, singles.take(5))
    }
}
