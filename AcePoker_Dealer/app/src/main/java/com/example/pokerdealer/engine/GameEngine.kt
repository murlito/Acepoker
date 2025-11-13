package com.example.pokerdealer.engine

import android.util.Log
import com.example.pokerdealer.data.Player
import java.lang.Integer.max

// Состояния игры
enum class GameStage {
    WAITING,
    PREFLOP,
    FLOP,
    TURN,
    RIVER,
    SHOWDOWN
}

class GameEngine {

    var handId: String = ""
        private set

    var stage: GameStage = GameStage.WAITING
        private set
    var pot: Int = 0
        private set
    var toCall: Int = 0
        private set
    var minRaise: Int = 0
        private set
    var activeSeat: Int = -1
        private set

    private var dealerSeat: Int = 0
    private var smallBlind: Int = 25
    private var bigBlind: Int = 50

    // --- ВОТ ГЛАВНОЕ ИСПРАВЛЕНИЕ: Карта того, кто уже ходил ---
    private var playerHasActed = mutableMapOf<Int, Boolean>()
    // --------------------------------------------------------

    val board = mutableListOf<Card>()
    private val deck = Deck()

    var playersInHand = mutableListOf<Player>()
        private set

    var holeCardsDealt = false
        private set

    fun startNewHand(players: List<Player>, dealerSeat: Int, sb: Int, bb: Int) {
        Log.d("GameEngine", "--- STARTING NEW HAND ---")
        this.handId = System.currentTimeMillis().toString()
        this.deck.reset()
        this.board.clear()
        // Сбрасываем игроков: folded = false, bet = 0
        this.playersInHand = players.map { it.copy(folded = false, bet = 0) }.toMutableList()
        this.stage = GameStage.PREFLOP
        this.dealerSeat = dealerSeat
        this.smallBlind = sb
        this.bigBlind = bb
        this.pot = 0
        this.holeCardsDealt = false

        // --- ИСПРАВЛЕНИЕ: Сбрасываем карту ходов ---
        this.playerHasActed.clear()
        playersInHand.forEach { playerHasActed[it.seat] = false }
        // ----------------------------------------

        val sbPlayerIndex = findNextPlayerIndex(dealerSeat)
        val bbPlayerIndex = findNextPlayerIndex(sbPlayerIndex)
        val sbPlayer = playersInHand[sbPlayerIndex]
        val bbPlayer = playersInHand[bbPlayerIndex]

        pot += sbPlayer.postBet(smallBlind)
        pot += bbPlayer.postBet(bigBlind)

        // --- ИСПРАВЛЕНИЕ: Блайнды считаются "походившими" ---
        playerHasActed[sbPlayer.seat] = true
        playerHasActed[bbPlayer.seat] = true
        // ------------------------------------------------

        this.toCall = bigBlind
        this.minRaise = bigBlind * 2
        this.activeSeat = playersInHand[findNextPlayerIndex(bbPlayerIndex)].seat

        Log.d("GameEngine", "Dealer: ${playersInHand[dealerSeat].name}, SB: ${sbPlayer.name}, BB: ${bbPlayer.name}")
        Log.d("GameEngine", "Pot: $pot, ToCall: $toCall, Active: seat ${activeSeat}")
    }

    fun playerAct(seat: Int, action: String, amount: Int): Boolean {
        if (seat != activeSeat || stage == GameStage.WAITING || stage == GameStage.SHOWDOWN) {
            Log.w("GameEngine", "Action received from NON-ACTIVE player $seat or game not in progress. Ignoring.")
            return false
        }

        val playerIndex = playersInHand.indexOfFirst { it.seat == seat }
        if (playerIndex == -1) return false

        val player = playersInHand[playerIndex]

        // --- ИСПРАВЛЕНИЕ: Отмечаем, что игрок походил ---
        playerHasActed[player.seat] = true
        // ---------------------------------------------

        Log.d("GameEngine", "Action from ${player.name}: $action, Amount: $amount")

        when (action) {
            "fold" -> {
                player.folded = true
            }
            "call" -> {
                val amountToPay = toCall - player.bet
                pot += player.postBet(amountToPay)
            }
            "raise" -> {
                // Проверяем, что рейз достаточный ИЛИ это all-in
                val isAllIn = (amount == player.stack + player.bet)
                if (amount < minRaise && !isAllIn) {
                    Log.w("GameEngine", "Raise amount $amount is less than minRaise $minRaise. Ignoring.")
                    return false
                }

                val amountToPay = amount - player.bet
                pot += player.postBet(amountToPay)

                val oldToCall = toCall
                toCall = amount

                // Рассчитываем следующий мин. рейз (разница между новой и старой ставкой)
                val raiseAmount = if (oldToCall == 0) amount else (amount - oldToCall)
                minRaise = amount + raiseAmount

                // --- ИСПРАВЛЕНИЕ: Сбрасываем "hasActed" для всех, кто не пошел all-in ---
                playerHasActed.keys.forEach { seatKey ->
                    if (playersInHand.any { it.seat == seatKey && !it.folded && it.stack > 0 }) {
                        playerHasActed[seatKey] = false
                    }
                }
                playerHasActed[player.seat] = true // Сам рейзер, конечно, походил
                // ------------------------------------------------------------------
            }
        }

        if (playersInHand.count { !it.folded } == 1) {
            Log.d("GameEngine", "Only one player left. Hand over.")
            endHand() // Заканчиваем раздачу
            return true
        }

        if (checkRoundOver()) {
            Log.d("GameEngine", "Round is over. Setting activeSeat to -1 and waiting for dealer.")
            activeSeat = -1 // <-- ЖДЕМ ДИЛЕРА, чтобы он нажал "Deal Flop"
        } else {
            // Раунд не окончен, передаем ход следующему
            val nextPlayerIndex = findNextPlayerIndex(playerIndex)
            activeSeat = playersInHand[nextPlayerIndex].seat
            Log.d("GameEngine", "Next player is ${playersInHand[nextPlayerIndex].name} (seat $activeSeat)")
        }

        return true
    }

    /**
     * Эта функция теперь вызывается ТОЛЬКО дилером
     * (через PokerServer.dealFlop/Turn/River)
     */
    fun advanceStreet() {
        Log.d("GameEngine", "Advancing street...")

        // --- ИСПРАВЛЕНИЕ: Сбрасываем карту ходов ---
        playerHasActed.clear()
        playersInHand.forEach {
            if (!it.folded && it.stack > 0) { // Только для тех, кто в игре и не all-in
                playerHasActed[it.seat] = false
            }
        }
        // ----------------------------------------

        // Сбрасываем ставки на *улице*
        playersInHand.forEach { it.bet = 0 }
        toCall = 0
        minRaise = bigBlind

        // Находим первого живого игрока слева от дилера
        val firstPlayerIndex = findNextPlayerIndex(dealerSeat)
        val activePlayersToAct = playersInHand.count { !it.folded && it.stack > 0 }

        if (activePlayersToAct < 2) {
            // Если меньше 2 игроков могут ходить (т.е. все all-in), торгов нет
            Log.d("GameEngine", "Less than 2 players can act. No betting round.")
            activeSeat = -1
        } else {
            activeSeat = playersInHand[firstPlayerIndex].seat
        }

        when (stage) {
            GameStage.PREFLOP -> {
                stage = GameStage.FLOP
                dealFlop()
            }
            GameStage.FLOP -> {
                stage = GameStage.TURN
                dealTurn()
            }
            GameStage.TURN -> {
                stage = GameStage.RIVER
                dealRiver()
            }
            GameStage.RIVER -> {
                stage = GameStage.SHOWDOWN
                activeSeat = -1 // Торги окончены
            }
            else -> {}
        }
        Log.d("GameEngine", "New stage: $stage. Active seat: $activeSeat")

        // Если торги не нужны (все all-in), автоматически переходим дальше
        if (activeSeat == -1 && stage != GameStage.SHOWDOWN && stage != GameStage.WAITING) {
            advanceStreet()
        }
    }

    // --- ИСПРАВЛЕНИЕ: Эта функция теперь проверяет И ставки, И кто походил ---
    private fun checkRoundOver(): Boolean {
        val activePlayers = playersInHand.filter { !it.folded }
        if (activePlayers.isEmpty()) return true

        val maxBet = activePlayers.maxOf { it.bet }

        // 1. Все ли ставки равны (или игрок all-in)?
        val allBetsEqual = activePlayers.all { it.bet == maxBet || it.stack == 0 }

        // 2. Все ли, кто *должен* был походить, *походили*?
        val allHaveActed = activePlayers.all {
            if (it.stack == 0) true // all-in игроки всегда "походили"
            else playerHasActed[it.seat] == true
        }

        Log.d("GameEngine", "checkRoundOver: allBetsEqual=$allBetsEqual, allHaveActed=$allHaveActed")
        return allBetsEqual && allHaveActed
    }
    // ----------------------------------------------------------------------

    private fun findNextPlayerIndex(startIndex: Int): Int {
        var currentIndex = (startIndex + 1) % playersInHand.size
        // Ищем игрока, который НЕ folded и НЕ all-in (stack > 0)
        while (playersInHand[currentIndex].folded || playersInHand[currentIndex].stack == 0) {
            currentIndex = (currentIndex + 1) % playersInHand.size
            if (currentIndex == startIndex) {
                Log.d("GameEngine", "findNextPlayerIndex: Cycled back to start.")
                // Если все остальные all-in или fold, возвращаем исходного
                return startIndex
            }
        }
        return currentIndex
    }

    fun dealHoleCards(playerCount: Int): List<List<Card>> {
        holeCardsDealt = true
        return List(playerCount) {
            listOf(deck.draw(), deck.draw())
        }
    }

    fun dealFlop(): List<Card> {
        if (board.isNotEmpty()) return emptyList()
        deck.draw() // Сжигаем карту
        val flopCards = listOf(deck.draw(), deck.draw(), deck.draw())
        board.addAll(flopCards)
        return flopCards
    }

    fun dealTurn(): Card? {
        if (board.size != 3) return null
        deck.draw() // Сжигаем карту
        val turnCard = deck.draw()
        board.add(turnCard)
        return turnCard
    }

    fun dealRiver(): Card? {
        if (board.size != 4) return null
        deck.draw() // Сжигаем карту
        val riverCard = deck.draw()
        board.add(riverCard)
        return riverCard
    }


    fun dealFlop(cards: List<Card>?): List<Card> {
        if (cards == null) return dealFlop()
        if (cards.size != 3) return emptyList()
        if (board.isNotEmpty()) return emptyList()
        
        deck.draw() // Сжигаем карту
        cards.forEach { deck.remove(it) }
        board.addAll(cards)
        return cards
    }

    fun dealTurn(card: Card?): Card? {
        if (card == null) return dealTurn()
        if (board.size != 3) return null
        
        deck.draw() // Сжигаем карту
        deck.remove(card)
        board.add(card)
        return card
    }

    fun dealRiver(card: Card?): Card? {
        if (card == null) return dealRiver()
        if (board.size != 4) return null
        
        deck.draw() // Сжигаем карту
        deck.remove(card)
        board.add(card)
        return card
    }
    fun endHand() {
        Log.d("GameEngine", "--- ENDING HAND ---")
        // TODO: Здесь должна быть логика расчета победителя и раздачи банка
        handId = ""
        board.clear()
        // Не сбрасываем игроков (seatPlayers), а только тех, кто был в раздаче
        playersInHand = mutableListOf()
        holeCardsDealt = false
        stage = GameStage.WAITING
        pot = 0
        toCall = 0
        minRaise = 0
        activeSeat = -1
        playerHasActed.clear()
    }
}