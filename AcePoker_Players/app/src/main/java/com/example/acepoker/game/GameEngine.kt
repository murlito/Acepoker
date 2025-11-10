package com.example.acepoker.game

import kotlin.math.max
import kotlin.random.Random

data class TableSnapshot(
    val street: Street,
    val pot: Int,
    val toCall: Int,
    val currentIndex: Int,
    val dealerIndex: Int,
    val smallBlind: Int,
    val bigBlind: Int,
    val board: List<GCard>,
    val players: List<Player>
)

interface Listener {
    fun onUpdate(s: TableSnapshot)
    fun onActionLog(text: String) {}
    fun onHandEnd(winnerIndex: Int, amount: Int, rank: String) {}
}

class GameEngine(
    private val listener: Listener,
    private val smallBlind: Int = 25,
    private val bigBlind: Int = 50,
    names: List<String>,
    stacks: List<Int>,
    humanSeatIndex: Int // индекс игрока-человека (0..N-1)
) {

    private val rnd = Random(System.currentTimeMillis())
    private val deck = Deck()

    val players = names.mapIndexed { i, n ->
        Player(i, n, stacks.getOrElse(i) { 10_000 }, i == humanSeatIndex)
    }.toMutableList()

    private var dealerIndex = 0
    private var currentIndex = 0
    private var street = Street.PREFLOP
    private var board = mutableListOf<GCard>()
    private var pot = 0
    private var maxBet = 0

    fun snapshot(): TableSnapshot = TableSnapshot(
        street = street,
        pot = pot,
        toCall = toCallFor(players[currentIndex]),
        currentIndex = currentIndex,
        dealerIndex = dealerIndex,
        smallBlind = smallBlind,
        bigBlind = bigBlind,
        board = board.toList(),
        players = players.map { p ->
            // Ручное глубокое копирование Player (т.к. hole не в конструкторе data-класса)
            val q = Player(p.seatIndex, p.name, p.stack, p.isHuman)
            q.folded = p.folded
            q.allIn = p.allIn
            q.betThisStreet = p.betThisStreet
            q.hole.addAll(p.hole)
            q
        }
    )

    private fun nextIndexFrom(i: Int): Int {
        var k = i
        do { k = (k + 1) % players.size } while (players[k].folded || players[k].allIn)
        return k
    }

    private fun activeCount(): Int = players.count { !it.folded && !it.allIn }
    private fun toCallFor(p: Player) = max(0, maxBet - p.betThisStreet)

    fun startNewHand() {
        // подготовка новой раздачи
        board.clear()
        pot = 0
        street = Street.PREFLOP
        maxBet = 0
        deck.reset(); deck.shuffle()
        players.forEach { it.resetForHand() }

        // кнопка дилера
        dealerIndex = (dealerIndex + 1) % players.size

        // блайнды
        val sbIndex = nextIndexFrom(dealerIndex)
        val bbIndex = nextIndexFrom(sbIndex)
        pot += players[sbIndex].pay(smallBlind)
        pot += players[bbIndex].pay(bigBlind)
        maxBet = bigBlind

        // раздаём по 2 карты
        repeat(2) {
            players.forEach { if (!it.folded) it.hole.add(deck.draw()) }
        }

        // первый ходит после BB
        currentIndex = nextIndexFrom(bbIndex)
        broadcast()

        // автоигра ботов
        stepBots()
    }

    private fun advanceStreet() {
        players.forEach { it.resetForStreet() }
        maxBet = 0
        street = when (street) {
            Street.PREFLOP -> { repeat(3) { board.add(deck.draw()) }; Street.FLOP }
            Street.FLOP   -> { board.add(deck.draw()); Street.TURN }
            Street.TURN   -> { board.add(deck.draw()); Street.RIVER }
            Street.RIVER  -> Street.SHOWDOWN
            Street.SHOWDOWN -> Street.SHOWDOWN
        }
        currentIndex = nextIndexFrom(dealerIndex)
        if (street == Street.SHOWDOWN) showdown()
        else { broadcast(); stepBots() }
    }

    private fun showdown() {
        val contenders = players.filter { !it.folded }
        var bestIdx = contenders.first().seatIndex
        var bestRank = HandEvaluator.bestOf(players[bestIdx].hole + board)
        for (p in contenders) {
            val r = HandEvaluator.bestOf(p.hole + board)
            if (r > bestRank) { bestIdx = p.seatIndex; bestRank = r }
        }
        players[bestIdx].stack += pot
        listener.onHandEnd(bestIdx, pot, "${bestRank.cat} ${bestRank.ranks}")
        pot = 0
        broadcast()
        startNewHand()
    }

    private fun everyoneCalledOrAllIn(): Boolean {
        if (activeCount() <= 1) return true
        for (p in players) {
            if (!p.folded && !p.allIn && p.betThisStreet != maxBet) return false
        }
        return true
    }

    private fun broadcast() = listener.onUpdate(snapshot())

    // ==== действия человека ====
    fun humanFold() {
        val p = players[currentIndex]
        if (!p.isHuman) return
        p.folded = true
        if (activeCount() == 1) {
            val winner = players.indexOfFirst { !it.folded }
            players[winner].stack += pot
            pot = 0
            broadcast()
            startNewHand()
            return
        }
        currentIndex = nextIndexFrom(currentIndex)
        broadcast()
        stepBots()
    }

    fun humanCall() {
        val p = players[currentIndex]
        if (!p.isHuman) return
        val toPay = toCallFor(p)
        pot += p.pay(toPay)
        if (everyoneCalledOrAllIn()) advanceStreet()
        else { currentIndex = nextIndexFrom(currentIndex); broadcast(); stepBots() }
    }

    fun humanRaise(minAdd: Int = bigBlind) {
        val p = players[currentIndex]
        if (!p.isHuman) return
        val need = toCallFor(p) + minAdd
        pot += p.pay(need)
        maxBet = max(maxBet, p.betThisStreet)
        currentIndex = nextIndexFrom(currentIndex)
        broadcast()
        stepBots()
    }

    // ==== простые боты ====
    private fun botAct(p: Player) {
        val toPay = toCallFor(p)
        val strength = startStrength(p.hole[0], p.hole[1]) // 0..1
        val r = rnd.nextFloat()
        when {
            toPay == 0 && r < 0.25f && strength > 0.5f -> { // иногда рейзим без ставки
                pot += p.pay(bigBlind)
                maxBet = max(maxBet, p.betThisStreet)
            }
            strength < 0.25f && r < 0.6f && toPay >= bigBlind -> {
                p.folded = true
            }
            r < 0.15f && strength > 0.7f -> { // агрессия
                pot += p.pay(toPay + bigBlind)
                maxBet = max(maxBet, p.betThisStreet)
            }
            else -> {
                pot += p.pay(toPay) // колл
            }
        }
    }

    private fun stepBots() {
        while (!players[currentIndex].isHuman && street != Street.SHOWDOWN) {
            botAct(players[currentIndex])

            if (activeCount() == 1) {
                val winner = players.indexOfFirst { !it.folded }
                players[winner].stack += pot
                pot = 0
                broadcast()
                startNewHand()
                return
            }
            if (everyoneCalledOrAllIn()) { advanceStreet(); return }

            currentIndex = nextIndexFrom(currentIndex)
            broadcast()
        }
    }

    /** грубая оценка силы стартовой руки 0..1 */
    private fun startStrength(a: GCard, b: GCard): Float {
        val high = maxOf(a.rank.v, b.rank.v)
        val pair = (a.rank == b.rank)
        val suited = (a.suit == b.suit)
        val gap = kotlin.math.abs(a.rank.v - b.rank.v)
        var s = (high - 5) / 9f
        if (pair) s += 0.35f
        if (suited) s += 0.07f
        if (gap >= 3) s -= 0.12f
        return s.coerceIn(0f, 1f)
    }
}
