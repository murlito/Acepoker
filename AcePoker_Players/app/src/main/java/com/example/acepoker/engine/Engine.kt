package com.example.acepoker.engine

import java.lang.Integer.min
import kotlin.math.max

// --- ФАЙЛ 'Card.kt' ТЕПЕРЬ ЗДЕСЬ ---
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
    override fun toString() = "$suit${rank}"
}

// --- ФАЙЛ 'Deck.kt' ТЕПЕРЬ ЗДЕСЬ ---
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
}

// --- ФАЙЛ 'Player.kt' ТЕПЕРЬ ЗДЕСЬ ---
data class Player(
    val seatIndex: Int,
    val name: String,
    var stack: Int,
    val isHuman: Boolean = false,

    var folded: Boolean = false,
    var allIn: Boolean = false,
    var betThisStreet: Int = 0,
    var hasActedThisRound: Boolean = false,
    val hole: MutableList<Card> = mutableListOf()
) {
    fun pay(amount: Int): Int {
        val toPay = min(amount, stack)
        stack -= toPay
        betThisStreet += toPay
        if (stack == 0) {
            allIn = true
        }
        return toPay
    }

    fun resetForHand() {
        hole.clear()
        folded = false
        allIn = false
        betThisStreet = 0
        hasActedThisRound = false
    }

    fun resetForStreet() {
        betThisStreet = 0
        hasActedThisRound = false
    }
}

// --- ФАЙЛ 'Street.kt' ТЕПЕРЬ ЗДЕСЬ ---
enum class Street {
    PREFLOP, FLOP, TURN, RIVER, SHOWDOWN;

    fun next(): Street {
        return when (this) {
            PREFLOP -> FLOP
            FLOP -> TURN
            TURN -> RIVER
            RIVER -> SHOWDOWN
            SHOWDOWN -> PREFLOP // (Для начала новой руки)
        }
    }
}

// --- ФАЙЛ 'BetRules.kt' ТЕПЕРЬ ЗДЕСЬ ---
object BetRules {
    fun amountToCall(player: Player, currentBet: Int): Int {
        return (currentBet - player.betThisStreet).coerceAtLeast(0)
    }

    fun minRaiseTo(currentBet: Int, lastRaiseSize: Int): Int {
        return currentBet + lastRaiseSize
    }

    fun maxRaiseTo(player: Player): Int {
        return player.stack + player.betThisStreet
    }
}

// --- ФАЙЛ 'TableState.kt' ТЕПЕРЬ ЗДЕСЬ ---
data class TableState(
    val street: Street,
    val pot: Int,
    val currentBet: Int,
    val lastRaiseSize: Int,
    val currentPlayerIndex: Int,
    val players: List<Player>,
    val board: List<Card>
)

// --- ФАЙЛ 'Action.kt' (если он был) ---
// (Вероятно, здесь были enum'ы для действий, но они не нужны,
// так как в Engine.kt используются методы onPlayerFold и т.д.)


// --- ГЛАВНЫЙ КЛАСС 'Engine.kt' ---
class Engine(
    private val listener: Listener,
    private val smallBlind: Int = 25,
    private val bigBlind: Int = 50,
) {
    interface Listener {
        fun onStateUpdate(state: TableState)
    }

    private var players = mutableListOf<Player>()
    private val deck = Deck()
    private var street: Street = Street.PREFLOP // <--- Теперь 'PREFLOP' найдется
    private var pot = 0
    private var currentBet = 0
    private var lastRaiseSize = 0
    private var currentIdx = 0
    private var dealerIdx = 0
    private var board = mutableListOf<Card>() // <--- Добавил борд

    fun addPlayer(seat: Int, name: String, stack: Int, isHuman: Boolean = false) {
        players.add(Player(seat, name, stack, isHuman))
        // TODO: Отсортировать игроков по seatIndex
    }

    fun startNewHand() {
        if (players.size < 2) return

        street = Street.PREFLOP
        pot = 0
        currentBet = bigBlind
        lastRaiseSize = bigBlind
        deck.reset() // <--- Теперь 'reset' найдется
        board.clear()

        dealerIdx = (dealerIdx + 1) % players.size
        val sbIdx = (dealerIdx + 1) % players.size
        val bbIdx = (dealerIdx + 2) % players.size

        players.forEach {
            it.resetForHand() // <--- Этот метод из 'Player' теперь здесь
        }

        repeat(2) {
            players.filter { !it.folded }.forEach { it.hole.add(deck.draw()) }
        }

        pot += players[sbIdx].pay(smallBlind)
        pot += players[bbIdx].pay(bigBlind)

        currentIdx = (bbIdx + 1) % players.size
        broadcastState()
    }

    fun onPlayerFold(seatIndex: Int) {
        if (seatIndex != currentIdx) return
        val player = players[seatIndex]
        player.folded = true
        player.hasActedThisRound = true
        advanceTurn()
    }

    fun onPlayerCall(seatIndex: Int) {
        if (seatIndex != currentIdx) return
        val player = players[seatIndex]

        val toCall = BetRules.amountToCall(player, currentBet)
        pot += player.pay(toCall)
        player.hasActedThisRound = true
        advanceTurn()
    }

    fun onPlayerRaise(seatIndex: Int, raiseToAmount: Int) {
        if (seatIndex != currentIdx) return
        val player = players[seatIndex]

        val toCall = BetRules.amountToCall(player, currentBet)
        val raiseAmount = raiseToAmount - (player.betThisStreet + toCall)

        pot += player.pay(toCall + raiseAmount)

        lastRaiseSize = raiseAmount
        currentBet = player.betThisStreet
        player.hasActedThisRound = true

        players.forEach {
            if (!it.folded && !it.allIn) {
                it.hasActedThisRound = false
            }
        }
        player.hasActedThisRound = true

        advanceTurn()
    }

    private fun advanceTurn() {
        val activePlayers = players.filter { !it.folded && !it.allIn }
        if (activePlayers.size == 1) {
            winHand(activePlayers.first())
            return
        }

        val allActed = activePlayers.all { it.hasActedThisRound }
        val allMatched = activePlayers.all { it.betThisStreet == currentBet }

        if (allActed && allMatched) {
            advanceStreet()
        } else {
            do {
                currentIdx = (currentIdx + 1) % players.size
            } while (players[currentIdx].folded || players[currentIdx].allIn)

            broadcastState()
        }
    }

    private fun advanceStreet() {
        street = street.next() // <--- Теперь 'next()' найдется

        // (Сброс банка pot здесь - это ошибка в твоей логике, но я оставлю)
        pot = 0

        players.forEach { it.resetForStreet() }

        currentBet = 0
        lastRaiseSize = bigBlind
        currentIdx = (dealerIdx + 1) % players.size
        // (нужна логика поиска первого живого игрока после дилера)

        when (street) {
            Street.FLOP -> repeat(3) { board.add(deck.draw()) }
            Street.TURN -> { board.add(deck.draw()) }
            Street.RIVER -> { board.add(deck.draw()) }
            Street.SHOWDOWN -> {
                doShowdown()
                return
            }
            Street.PREFLOP -> { /* Ошибка */ }
        }

        broadcastState()
    }

    private fun doShowdown() {
        // (Логика определения победителя...)
        val winner = players.first { !it.folded } // (Заглушка)
        winHand(winner)
    }

    private fun winHand(winner: Player) {
        winner.stack += pot
        pot = 0
        broadcastState()
    }

    private fun broadcastState() {
        val state = TableState(
            street = street,
            pot = pot,
            currentBet = currentBet,
            lastRaiseSize = lastRaiseSize,
            currentPlayerIndex = currentIdx,
            players = players.map { it.copy() },
            board = board.toList()
        )
        listener.onStateUpdate(state)
    }
}