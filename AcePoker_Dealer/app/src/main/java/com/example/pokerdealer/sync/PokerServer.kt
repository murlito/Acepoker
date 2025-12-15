package com.example.pokerdealer.sync

import android.util.Log
import com.example.pokerdealer.api.AcePokerApi
import com.example.pokerdealer.data.Player
import com.example.pokerdealer.engine.GameEngine
import com.example.pokerdealer.engine.GameStage
import com.example.pokerdealer.engine.HandEvaluator
import kotlinx.coroutines.*
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

class PokerServer(
    private val port: Int = 49377, 
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    var dealerId: Int = -1,
    var tableName: String = "Table 1"
) : AutoCloseable {

    interface DealerCallbacks {
        fun onJoinRequest(req: JoinRequest)
        fun onAddStackRequest(req: AddStackRequest, playerSeat: Int, playerName: String)
        fun onTableState(state: NetState)
        fun onTipRequest(req: TipRequest, playerSeat: Int, playerName: String)
        fun onTipApproved(playerName: String, amount: Int, totalTips: Int)
    }

    companion object { private const val TAG = "PokerServer" }

    var callbacks: DealerCallbacks? = null
    private var job: Job? = null
    private var server: ServerSocket? = null
    private val pending = ConcurrentHashMap<String, BufferedWriter>()
    private val approved = ConcurrentHashMap<Int, BufferedWriter>()
    private val writerToSeat = ConcurrentHashMap<BufferedWriter, Int>()
    private val seatPlayers = ConcurrentHashMap<Int, NetPlayer>()
    
    data class StackRequest(val request: AddStackRequest, val seat: Int, val playerName: String)
    private val pendingStackRequests = ConcurrentHashMap<String, StackRequest>()
    
    // --- TIP SYSTEM ---
    private val totalTips = java.util.concurrent.atomic.AtomicInteger(0)
    data class PendingTip(val request: TipRequest, val seat: Int, val playerName: String)
    private val pendingTipRequests = ConcurrentHashMap<String, PendingTip>()
    
    // --- PLAYER INFO (for dealer info dialog) ---
    data class PlayerInfo(val initialStack: Int, val joinTimeMillis: Long)
    private val playerInfoMap = ConcurrentHashMap<Int, PlayerInfo>()

    // --- Управляем состоянием сами ---
    private var currentStage: String = "WAITING"
    private var currentPot: Int = 0
    private var currentToCall: Int = 0
    private var currentActiveSeat: Int = -1
    private val currentBoard = mutableListOf<String>()
    private val currentDeck = mutableListOf<String>()
    
    // --- SHOWDOWN INFO: Раскрытые карты и комбинации для отображения ---
    private var currentShowdownInfo: List<ShowdownInfo>? = null

    // ===============================================
    private var pendingStageTransition: String? = null  // FLOP/TURN/RIVER - применяется в endBettingRound
    // --- ДОБАВЛЕНО: Для правильного завершения раунда (Шаг 7) ---
    // ===============================================
    /** Место игрока, который должен ходить ПОСЛЕДНИМ в раунде ПО УМОЛЧАНИЮ
     * (BB на префлопе, Button/последний игрок на постфлопе) */
    private var defaultRoundClosingPlayer: Int = -1
    /** Был ли сделан Bet/Raise в ТЕКУЩЕМ раунде торгов? */
    private var aggressiveActionOccurredThisRound: Boolean = false
    // =================== КОНЕЦ ДОБАВЛЕНИЯ ===================

    private fun createShuffledDeck(): List<String> {
        val suits = listOf("s", "h", "d", "c")
        val ranks = listOf("2", "3", "4", "5", "6", "7", "8", "9", "t", "j", "q", "k", "a")
        val deck = mutableListOf<String>()
        for (suit in suits) {
            for (rank in ranks) {
                deck.add("$suit$rank") // Формат 's2', 'ha', 'dt'
            }
        }
        deck.shuffle()
        Log.d(TAG, "Колода создана и перемешана (${deck.size} карт)")
        return deck
    }

    private fun drawCard(): String {
        if (currentDeck.isEmpty()) {
            Log.w(TAG, "Колода пуста! Тасуем заново.")
            currentDeck.addAll(createShuffledDeck())
        }
        return currentDeck.removeFirst()
    }

    private var dealerSeat = 0 // TODO: Сделать изменяемым
    private var currentSbSeat = -1
    private var currentBbSeat = -1
    private var smallBlind = 25
    private var bigBlind = 50

    fun getDealerSeat(): Int = dealerSeat
    fun getSbSeat(): Int = currentSbSeat
    fun getBbSeat(): Int = currentBbSeat

    fun setBlinds(sb: Int, bb: Int) {
        smallBlind = sb.coerceAtLeast(1)
        bigBlind = bb.coerceAtLeast(smallBlind * 2)
        Log.i(TAG, "Blinds updated: SB=$smallBlind, BB=$bigBlind")
    }

    fun getSmallBlind(): Int = smallBlind
    fun getBigBlind(): Int = bigBlind

    private var autoActionJob: Job? = null
    private var lastAggressorSeat: Int = -1 // Место игрока, который ПОСЛЕДНИМ сделал Bet/Raise
    private var lastRaiseSize: Int = 0 // Размер последнего рейза (для расчёта minRaise)
    
    // --- TRACKING: Кто уже походил в текущем раунде ---
    private val playerHasActed = mutableMapOf<Int, Boolean>()
    
    // --- SIDE POTS ---
    data class Pot(val amount: Int, val eligibleSeats: List<Int>)
    private val sidePots = mutableListOf<Pot>()
    
    // --- HAND HISTORY ---
    data class HandAction(
        val street: String,
        val playerName: String,
        val actionType: String,
        val amount: Int = 0
    )
    private val handActions = mutableListOf<HandAction>()
    private val startingStacks = mutableMapOf<Int, Int>()

    fun start() {
        Log.d(TAG, "Пытаюсь запустить сервер на порту $port...")
        job = scope.launch {
            try {
                server = ServerSocket(port)
                Log.i(TAG, "СЕРВЕР УСПЕШНО ЗАПУЩЕН на ${server!!.localSocketAddress}")

                while (isActive) {
                    val socket = server!!.accept()
                    Log.i(TAG, "Новый клиент пытается подключиться: ${socket.remoteSocketAddress}")
                    handleClient(socket)
                }
            } catch (e: Exception) {
                if (e !is java.net.SocketException) {
                    Log.e(TAG, "Критическая ошибка сервера", e)
                }
            } finally {
                Log.w(TAG, "Сервер остановлен.")
            }
        }
    }

    private fun handleClient(socket: Socket) = scope.launch {
        // ... (handleClient без изменений) ...
        val clientAddress = socket.remoteSocketAddress.toString()
        Log.d(TAG, "[$clientAddress] Начинаю обработку клиента...")

        var writer: BufferedWriter? = null
        var clientId: String? = null
        var seat: Int? = null

        try {
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream()))

            Log.d(TAG, "[$clientAddress] Читатель и Писатель созданы.")

            var line: String?
            while (reader.readLine().also { line = it } != null) {

                Log.i(TAG, "[$clientAddress] ПОЛУЧЕНО СООБЩЕНИЕ: $line")

                if (line.isNullOrBlank()) continue

                try {
                    val decodedMsg = NetModels.decode(line!!)

                    when (decodedMsg) {
                        is JoinRequest -> {
                            Log.d(TAG, "[$clientAddress] Сообщение распознано как JoinRequest от '${decodedMsg.name}'")
                            clientId = decodedMsg.id
                            pending[decodedMsg.id] = writer // Добавляем в ожидание
                            callbacks?.onJoinRequest(decodedMsg) // Отправляем в UI для подтверждения
                        }
                        is AddStackRequest -> {
                            val playerSeat = writerToSeat[writer]
                            if (playerSeat != null) {
                                val player = seatPlayers[playerSeat]
                                if (player != null) {
                                    Log.d(TAG, "[$clientAddress] AddStackRequest от '${player.name}' на сумму ${decodedMsg.amount}")
                                    pendingStackRequests[decodedMsg.id] = StackRequest(decodedMsg, playerSeat, player.name)
                                    callbacks?.onAddStackRequest(decodedMsg, playerSeat, player.name)
                                } else {
                                    Log.w(TAG, "[$clientAddress] AddStackRequest, но игрок не найден")
                                }
                            } else {
                                Log.w(TAG, "[$clientAddress] AddStackRequest от неизвестного игрока")
                            }
                        }
                        is PlayerAction -> {
                            Log.d(TAG, "[$clientAddress] Сообщение распознано как PlayerAction")
                            val playerSeat = writerToSeat[writer] // Находим место игрока по его writer'у
                            if (playerSeat != null) {
                                handlePlayerAction(playerSeat, decodedMsg)
                            } else {
                                Log.w(TAG, "[$clientAddress] Получено PlayerAction, но игрок не сидит за столом (writer не найден).")
                            }
                        }
                        is TipRequest -> {
                            val playerSeat = writerToSeat[writer]
                            if (playerSeat != null) {
                                val player = seatPlayers[playerSeat]
                                if (player != null && decodedMsg.amount > 0) {
                                    Log.d(TAG, "[$clientAddress] TipRequest от '${player.name}' на сумму ${decodedMsg.amount}")
                                    pendingTipRequests[decodedMsg.id] = PendingTip(decodedMsg, playerSeat, player.name)
                                    callbacks?.onTipRequest(decodedMsg, playerSeat, player.name)
                                } else {
                                    Log.w(TAG, "[$clientAddress] TipRequest: invalid player or amount")
                                }
                            } else {
                                Log.w(TAG, "[$clientAddress] TipRequest от неизвестного игрока")
                            }
                        }
                        is ScannedCards -> {
                            // Игрок отсканировал свои карты и отправил на сервер
                            val playerSeat = writerToSeat[writer]
                            if (playerSeat != null && decodedMsg.cards.size >= 2) {
                                val player = seatPlayers[playerSeat]
                                if (player != null) {
                                    // Сохраняем отсканированные карты игрока
                                    seatPlayers[playerSeat] = player.copy(cards = decodedMsg.cards.take(2))
                                    Log.i(TAG, "[$clientAddress] SCANNED CARDS от '${player.name}': ${decodedMsg.cards}")
                                    
                                    // Broadcast обновленное состояние всем
                                    broadcastTableState()
                                } else {
                                    Log.w(TAG, "[$clientAddress] ScannedCards: player not found")
                                }
                            } else {
                                Log.w(TAG, "[$clientAddress] ScannedCards: invalid seat or cards count")
                            }
                        }
                        else -> {
                            Log.w(TAG, "[$clientAddress] Получено неизвестное, но корректное сообщение: ${decodedMsg?.javaClass?.simpleName}")
                        }
                    }

                } catch (e: Exception) {
                    Log.e(TAG, "[$clientAddress] НЕ УДАЛОСЬ распознать (декодировать) сообщение: $line", e)
                }
            }

        } catch (e: Exception) {
            Log.e(TAG, "[$clientAddress] КРИТИЧЕСКАЯ ОШИБКА в handleClient (вероятно, обрыв связи)", e)

        } finally {
            Log.w(TAG, "[$clientAddress] Клиент отключился.")
            if (clientId != null) {
                pending.remove(clientId)
            }
            if (writer != null) {
                seat = writerToSeat[writer]
                if (seat != null) {
                    Log.d(TAG, "[$clientAddress] Игрок на месте $seat (${seatPlayers[seat]?.name}) покидает стол.")
                    writerToSeat.remove(writer)
                    approved.remove(seat)
                    seatPlayers.remove(seat)
                    if (seat == currentActiveSeat) {
                        Log.w(TAG, "Игрок $seat отключился во время своего хода. Форсируем Fold.")
                        handlePlayerAction(seat, PlayerAction("fold"))
                    }
                    // Если игроков меньше 2 и игра идёт - сбросить стол
                    checkAndResetTableIfNeeded()
                }
            }
            broadcastTableState()
            socket.close()
        }
    }


    suspend fun approveJoin(req: JoinRequest, @Suppress("UNUSED_PARAMETER") seatHint: Int): Boolean { return true }
    suspend fun rejectJoin(req: JoinRequest, reason: String) { /* ... */ }

    fun broadcastTableState(excludeWriter: BufferedWriter? = null) {
        val state = currentState()
        val msg = NetModels.encode(state)
        broadcastMessage(msg, excludeWriter)
        callbacks?.onTableState(state)
    }

    private fun startAutoActionTimer(seatToAct: Int) {
        autoActionJob?.cancel() // Отменяем старый таймер
        Log.d(TAG, "Запуск 30-секундного таймера для места $seatToAct")
        autoActionJob = scope.launch {
            delay(30000) // 30 секунд
            Log.i(TAG, "Таймер для места $seatToAct вышел! Вызов forceFold...")
            handlePlayerAction(seatToAct, PlayerAction("fold")) // Имитируем авто-фолд
        }
    }

    private fun currentState(): NetState {
        val playersList = seatPlayers.values.toList()
        
        // minRaise = currentToCall + размер последнего рейза (или bigBlind если рейза не было)
        val effectiveRaiseSize = if (lastRaiseSize > 0) lastRaiseSize else bigBlind
        val calculatedMinRaise = currentToCall + effectiveRaiseSize

        return NetState(
            players = playersList,
            canStart = playersList.size >= 2,
            stage = currentStage,
            board = currentBoard.toList(),
            pot = currentPot,
            toCall = currentToCall,
            minRaise = calculatedMinRaise,
            activeSeat = currentActiveSeat,
            smallBlind = smallBlind,
            bigBlind = bigBlind,
            dealerSeat = dealerSeat,
            sbSeat = currentSbSeat,
            bbSeat = currentBbSeat,
            showdownInfo = currentShowdownInfo  // Раскрытые карты при SHOWDOWN
        )
    }

    // ===============================================
    // --- ИСПРАВЛЕНИЕ: startHand (Шаг 7) ---
    // ===============================================
    @Synchronized
    fun startHand(): Boolean {
        Log.i(TAG, "Вызов startHand()...")
        newHandInternal()

        val players = seatPlayers.values.toList().filter { it.stack > 0 }.sortedBy { it.seat }
        if (players.size < 2) {
            Log.w(TAG, "Нельзя начать раздачу, игроков < 2")
            return false
        }
        
        startingStacks.clear()
        players.forEach { startingStacks[it.seat] = it.stack }
        Log.d(TAG, "Starting stacks captured: $startingStacks")

        Log.d(TAG, "Начинаем раздачу для ${players.size} игроков.")
        currentStage = "PREFLOP"

        // Ротация дилера (Button двигается на следующего активного игрока)
        dealerSeat = getNextActiveSeat(dealerSeat, players)
        Log.d(TAG, "Дилер (Button) на месте: $dealerSeat")

        val isHeadsUp = players.size == 2
        val sbSeat: Int
        val bbSeat: Int

        if (isHeadsUp) {
            // В heads-up: Button = SB
            sbSeat = dealerSeat
            bbSeat = getNextActiveSeat(sbSeat, players)
            Log.d(TAG, "Heads-up: Button/SB=$sbSeat, BB=$bbSeat")
        } else {
            // При 3+ игроках: SB слева от Button, BB слева от SB
            sbSeat = getNextActiveSeat(dealerSeat, players)
            bbSeat = getNextActiveSeat(sbSeat, players)
            Log.d(TAG, "Button=$dealerSeat, SB=$sbSeat, BB=$bbSeat")
        }

        currentSbSeat = sbSeat
        currentBbSeat = bbSeat

        // Снимаем блайнды с проверкой на достаточность фишек
        val sbPlayer = seatPlayers[sbSeat]
        val bbPlayer = seatPlayers[bbSeat]

        var actualSB = smallBlind
        var actualBB = bigBlind

        if (sbPlayer != null) {
            val sbAmount = min(smallBlind, sbPlayer.stack)
            val sbIsAllIn = (sbAmount == sbPlayer.stack)
            actualSB = sbAmount
            
            seatPlayers[sbSeat] = sbPlayer.copy(
                stack = sbPlayer.stack - sbAmount,
                bet = sbAmount,
                allIn = sbIsAllIn,
                totalPutInPot = sbPlayer.totalPutInPot + sbAmount,
                frontChips = sbAmount
            )
            
            if (sbIsAllIn) {
                Log.i(TAG, "SB (место $sbSeat) идет ALL-IN на блайнде ($sbAmount/$smallBlind)")
            }
        }
        
        if (bbPlayer != null) {
            val bbAmount = min(bigBlind, bbPlayer.stack)
            val bbIsAllIn = (bbAmount == bbPlayer.stack)
            actualBB = bbAmount
            
            seatPlayers[bbSeat] = bbPlayer.copy(
                stack = bbPlayer.stack - bbAmount,
                bet = bbAmount,
                allIn = bbIsAllIn,
                totalPutInPot = bbPlayer.totalPutInPot + bbAmount,
                frontChips = bbAmount
            )
            
            if (bbIsAllIn) {
                Log.i(TAG, "BB (место $bbSeat) идет ALL-IN на блайнде ($bbAmount/$bigBlind)")
            }
        }

        currentPot = 0
        currentToCall = actualBB

        // --- ВАЖНО: Получаем ОБНОВЛЁННЫЙ список игроков после вычитания блайндов ---
        val updatedPlayers = seatPlayers.values.toList()
            .filter { !it.folded && it.stack > 0 }
            .sortedBy { it.seat }
        
        // --- Инициализация трекинга "кто походил" ---
        playerHasActed.clear()
        updatedPlayers.forEach { 
            playerHasActed[it.seat] = false 
        }
        // BB и SB уже "походили" в смысле ставки, но BB получает опцию!
        // SB отмечаем как "не походил" - он должен будет действовать
        // BB тоже "не походил" - у него опция
        Log.d(TAG, "playerHasActed инициализирован: $playerHasActed")

        // Используем новые функции для определения порядка ходов (с обновлёнными данными)
        currentActiveSeat = findFirstPlayerToAct(updatedPlayers)
        defaultRoundClosingPlayer = findLastPlayerToAct(updatedPlayers)
        lastAggressorSeat = bbSeat
        aggressiveActionOccurredThisRound = true

        Log.d(TAG, "Первый ходит: $currentActiveSeat, Последний: $defaultRoundClosingPlayer")

        val handId = UUID.randomUUID().toString()

        scope.launch {
            approved.forEach { (seat, writer) ->
                val player = seatPlayers[seat]
                if (player != null && players.any { p -> p.seat == seat }) {
                    val realCards = listOf(drawCard(), drawCard())
                    seatPlayers[seat] = player.copy(cards = realCards, folded = false)
                    val msg = NetModels.encode(HoleCards(handId, realCards))
                    sendMessage(writer, msg)
                } else if (player != null) {
                    seatPlayers[seat] = player.copy(cards = emptyList(), folded = true, bet = 0, allIn = false)
                }
            }

            delay(100)
            broadcastTableState()
            Log.i(TAG, "Раздача началась. Этап: $currentStage, Ходит: $currentActiveSeat")

            startAutoActionTimer(currentActiveSeat)
        }

        return true
    }


    // =======================================================
    // --- ИСПРАВЛЕНИЕ: handlePlayerAction (Шаг 7) ---
    // =======================================================
    @Synchronized
    private fun handlePlayerAction(seat: Int, action: PlayerAction) {
        if (seat != currentActiveSeat && currentStage != "WAITING") {
            Log.w(TAG, "Получено действие от места $seat, но сейчас ходит $currentActiveSeat ($currentStage). Игноруем.")
            return
        }

        val player = seatPlayers[seat]
        if (player == null || (player.folded && action.actionType != "noop")) { // Allow noop even if folded
            Log.w(TAG, "Игрок $seat не найден или уже сфолдил ($currentStage). Игнорируем ${action.actionType}.")
            return
        }

        // 1. Отменяем таймер авто-фолда
        autoActionJob?.cancel()
        Log.d(TAG, "Таймер для $seat отменен ($currentStage). Обработка действия: ${action.actionType}")


        // 2. Обрабатываем действие С ВАЛИДАЦИЕЙ
        var playerMadeAggressiveAction = false
        when (action.actionType) {
            "fold" -> {
                // При фолде сбрасываем frontChips чтобы фишки исчезли визуально
                seatPlayers[seat] = player.copy(folded = true, frontChips = 0)
                Log.i(TAG, "Игрок $seat: FOLD")
            }
            
            "check" -> {
                // ВАЛИДАЦИЯ: Check разрешен только когда игрок уже уравнял ставку
                if (currentToCall > player.bet) {
                    Log.w(TAG, "Игрок $seat: CHECK недопустим (ToCall=$currentToCall > Bet=${player.bet}). Требуется Call или Fold.")
                    return // Игнорируем недопустимое действие
                }
                // Check = пропуск хода без ставки
                Log.i(TAG, "Игрок $seat: CHECK (ToCall=$currentToCall, Bet=${player.bet})")
            }
            
            "bet" -> {
                // BET возможен ТОЛЬКО если currentToCall == 0 (никто ещё не ставил на этой улице)
                if (currentToCall > 0) {
                    Log.w(TAG, "Игрок $seat: BET недопустим когда currentToCall=$currentToCall. Используйте RAISE.")
                    return
                }
                
                val betAmount = action.amount
                
                // ВАЛИДАЦИЯ: Минимальная ставка = bigBlind
                if (betAmount < bigBlind && betAmount < player.stack) {
                    Log.w(TAG, "Игрок $seat: BET недопустим (сумма $betAmount < минимум $bigBlind). Требуется минимум $bigBlind или All-In.")
                    return
                }
                
                val actualBet = min(betAmount, player.stack)
                val newStack = player.stack - actualBet
                val isAllIn = (newStack == 0)
                
                seatPlayers[seat] = player.copy(
                    bet = actualBet,
                    stack = newStack,
                    allIn = isAllIn,
                    totalPutInPot = player.totalPutInPot + actualBet,
                    frontChips = player.frontChips + actualBet
                )
                
                currentToCall = actualBet
                lastRaiseSize = actualBet // Размер бета = сам бет
                lastAggressorSeat = seat
                aggressiveActionOccurredThisRound = true
                playerMadeAggressiveAction = true
                
                if (isAllIn) {
                    Log.i(TAG, "Игрок $seat: BET ALL-IN ($actualBet) -> Stack=0")
                } else {
                    Log.i(TAG, "Игрок $seat: BET $actualBet -> Stack=$newStack")
                }
            }
            
            "call" -> {
                // ВАЛИДАЦИЯ: Вычисляем сумму для колла с учетом стека
                val amountNeeded = currentToCall - player.bet
                val amountToCall = min(amountNeeded, player.stack)
                val finalBet = player.bet + amountToCall
                val newStack = player.stack - amountToCall
                // All-in когда стек = 0 (независимо от того, хватило ли на полный колл)
                val isAllIn = (newStack == 0)
                
                seatPlayers[seat] = player.copy(
                    bet = finalBet, 
                    stack = newStack,
                    allIn = isAllIn,
                    totalPutInPot = player.totalPutInPot + amountToCall,
                    frontChips = player.frontChips + amountToCall
                )
                
                if (isAllIn) {
                    Log.i(TAG, "Игрок $seat: CALL ALL-IN ($amountToCall из $amountNeeded) -> Bet=$finalBet, Stack=$newStack")
                } else {
                    Log.i(TAG, "Игрок $seat: CALL ($amountToCall) -> Bet=$finalBet, Stack=$newStack (ToCall=$currentToCall)")
                }
            }
            
            "raise" -> {
                // RAISE возможен ТОЛЬКО если currentToCall > 0 (кто-то уже поставил)
                // Если currentToCall == 0, нужно использовать BET
                // Но на PREFLOP currentToCall = BB, так что raise всегда валиден
                
                val raiseAmount = action.amount // Полная сумма ставки игрока
                
                // ВАЛИДАЦИЯ 1: Минимальный рейз (currentToCall + размер последнего рейза или bigBlind)
                val effectiveRaiseSize = if (lastRaiseSize > 0) lastRaiseSize else bigBlind
                val minRaise = currentToCall + effectiveRaiseSize
                if (raiseAmount < minRaise && raiseAmount < player.stack + player.bet) {
                    Log.w(TAG, "Игрок $seat: RAISE недопустим (сумма $raiseAmount < минимум $minRaise). Требуется минимум $minRaise или All-In.")
                    return // Игнорируем недопустимое действие
                }
                
                // ВАЛИДАЦИЯ 2: Проверка достаточности фишек
                val amountToAdd = raiseAmount - player.bet
                val maxPossible = player.stack + player.bet // Максимально возможная ставка
                
                val finalRaiseAmount: Int
                val finalStack: Int
                val isAllIn: Boolean
                val actualAmountAdded: Int
                
                if (raiseAmount > maxPossible) {
                    // Недостаточно фишек - автоматический All-In на всю сумму
                    finalRaiseAmount = maxPossible
                    finalStack = 0
                    isAllIn = true
                    actualAmountAdded = player.stack
                    Log.i(TAG, "Игрок $seat: RAISE ALL-IN (попытка $raiseAmount, фактически $finalRaiseAmount) -> Stack=0")
                } else {
                    finalRaiseAmount = raiseAmount
                    finalStack = player.stack - amountToAdd
                    isAllIn = (finalStack == 0)
                    actualAmountAdded = amountToAdd
                    if (isAllIn) {
                        Log.i(TAG, "Игрок $seat: RAISE ALL-IN ($finalRaiseAmount) -> Stack=0")
                    } else {
                        Log.i(TAG, "Игрок $seat: RAISE до $finalRaiseAmount (+${finalRaiseAmount - player.bet}) -> Stack=$finalStack")
                    }
                }
                
                seatPlayers[seat] = player.copy(
                    bet = finalRaiseAmount, 
                    stack = finalStack,
                    allIn = isAllIn,
                    totalPutInPot = player.totalPutInPot + actualAmountAdded,
                    frontChips = player.frontChips + actualAmountAdded
                )

                // --- ВАЖНО: Обновляем агрессора, размер рейза и флаг ---
                lastAggressorSeat = seat
                aggressiveActionOccurredThisRound = true
                
                // Рассчитываем размер текущего рейза
                val raiseIncrement = finalRaiseAmount - currentToCall
                val previousRaiseSize = if (lastRaiseSize > 0) lastRaiseSize else bigBlind
                
                // ВАЖНО: lastRaiseSize обновляется ТОЛЬКО если рейз >= предыдущего
                // Short all-in не уменьшает minRaise для следующего игрока!
                if (raiseIncrement >= previousRaiseSize) {
                    lastRaiseSize = raiseIncrement
                    Log.d(TAG, "lastRaiseSize обновлен: $raiseIncrement (был $previousRaiseSize)")
                } else {
                    Log.d(TAG, "Short all-in: lastRaiseSize остается $lastRaiseSize (рейз $raiseIncrement < $previousRaiseSize)")
                }
                
                currentToCall = finalRaiseAmount // Новая сумма для колла
                playerMadeAggressiveAction = true
            }
            
            "noop" -> { // Ничего не делаем, нужно для отладки или пропуска хода
                Log.d(TAG, "Игрок $seat: NOOP")
            }
        }

        // --- ВАЖНО: Отмечаем что игрок походил ---
        if (action.actionType != "noop") {
            playerHasActed[seat] = true
            Log.d(TAG, "Игрок $seat походил. playerHasActed: $playerHasActed")
            
            handActions.add(HandAction(
                street = currentStage,
                playerName = player.name,
                actionType = action.actionType,
                amount = action.amount
            ))
            Log.d(TAG, "HandAction recorded: ${action.actionType} by ${player.name} on $currentStage")
        }
        
        // Если был рейз - все остальные должны походить снова!
        if (playerMadeAggressiveAction) {
            seatPlayers.values.filter { !it.folded && it.stack > 0 && it.seat != seat }.forEach {
                playerHasActed[it.seat] = false
            }
            Log.d(TAG, "Рейз! Все (кроме $seat) должны походить снова: $playerHasActed")
        }

        // 3. --- ПРОВЕРКА: ОСТАЛСЯ ЛИ ТОЛЬКО ОДИН АКТИВНЫЙ ИГРОК? ---
        val activePlayers = seatPlayers.values.toList()
            .filter { !it.folded } // Все, кто не сфолдил
            .sortedBy { it.seat }

        Log.d(TAG, "Активных игроков (не folded): ${activePlayers.size}")

        if (activePlayers.size == 1) {
            Log.i(TAG, "Остался только один игрок (Место ${activePlayers[0].seat}). Раздача завершена.")
            endHandAndAwardPot(activePlayers[0].seat)
            broadcastTableState()
            return
        }

        // 4. --- ПРОВЕРКА ОКОНЧАНИЯ РАУНДА ТОРГОВ ---
        // Используем новую функцию isRoundComplete()
        if (isRoundComplete()) {
            Log.i(TAG, "Раунд торгов завершен: все игроки уравняли ставку или all-in.")
            endBettingRound()
        } else {
            // Раунд не окончен, передаем ход следующему игроку
            val nextSeat = getNextActiveSeat(seat)
            
            if (nextSeat == -1) {
                // Нет игроков, которые могут действовать (все all-in или folded)
                Log.w(TAG, "Нет игроков для хода (все all-in или folded). Завершаем раунд.")
                endBettingRound()
            } else {
                // ВАЖНО: Проверка на зацикливание - если следующий игрок уже походил
                // и нет агрессивного действия (все чекают), раунд должен завершиться
                val nextPlayerActed = playerHasActed[nextSeat] == true
                val nextPlayer = seatPlayers[nextSeat]
                val nextPlayerMatched = nextPlayer?.bet == currentToCall
                
                if (nextPlayerActed && nextPlayerMatched && !aggressiveActionOccurredThisRound) {
                    // Все походили и чекнули - раунд завершен
                    Log.i(TAG, "Все игроки походили (check-check), завершаем раунд торгов")
                    endBettingRound()
                } else {
                    currentActiveSeat = nextSeat
                    Log.i(TAG, "Ход переходит к месту $currentActiveSeat")
                    startAutoActionTimer(currentActiveSeat)
                }
            }
        }

        // 5. Отправляем всем новое состояние
        broadcastTableState()
    }

    // =================== КОНЕЦ ИСПРАВЛЕНИЯ ===================

    /**
     * Проверяет, завершен ли раунд торгов.
     * Раунд завершен, когда ВСЕ активные игроки (не folded):
     * 1. Уравняли ставку (bet == currentToCall) ИЛИ all-in
     * 2. Походили хотя бы раз в этом раунде (playerHasActed[seat] == true)
     */
    private fun isRoundComplete(): Boolean {
        val activePlayers = seatPlayers.values.filter { !it.folded }
        
        Log.d(TAG, "=== isRoundComplete CHECK ===")
        Log.d(TAG, "currentToCall=$currentToCall, playerHasActed=$playerHasActed")
        Log.d(TAG, "Active players: ${activePlayers.map { "seat=${it.seat} bet=${it.bet} stack=${it.stack}" }}")
        
        // Если остался 1 или меньше игроков - раунд точно завершен
        if (activePlayers.size <= 1) {
            Log.d(TAG, "isRoundComplete: TRUE (<=1 активных игроков)")
            return true
        }
        
        // Считаем игроков которые могут действовать (не all-in)
        val playersWhoCanAct = activePlayers.filter { it.stack > 0 }
        Log.d(TAG, "Players who can act (stack>0): ${playersWhoCanAct.size}")
        
        // Проверяем каждого активного игрока
        for (player in activePlayers) {
            // All-in игроки всегда "готовы"
            if (player.stack == 0) {
                Log.d(TAG, "isRoundComplete: Игрок ${player.seat} ALL-IN, пропускаем")
                continue
            }
            
            // Проверяем: уравнял ли ставку И походил ли?
            val hasMatched = player.bet == currentToCall
            val hasActed = playerHasActed[player.seat] == true
            
            if (!hasMatched || !hasActed) {
                Log.d(TAG, "isRoundComplete: Игрок ${player.seat} НЕ готов (bet=${player.bet}, toCall=$currentToCall, matched=$hasMatched, acted=$hasActed, inMap=${playerHasActed.containsKey(player.seat)})")
                return false
            }
            Log.d(TAG, "isRoundComplete: Игрок ${player.seat} ГОТОВ")
        }
        
        Log.d(TAG, "isRoundComplete: ВСЕ игроки готовы! Раунд завершен.")
        return true
    }

    /**
     * Находит следующего активного игрока, который может действовать.
     * Пропускает игроков с folded = true или stack = 0 (all-in).
     */
    private fun getNextActiveSeat(fromSeat: Int): Int {
        val playersWhoCanAct = seatPlayers.values
            .filter { !it.folded && it.stack > 0 }
            .sortedBy { it.seat }
        
        if (playersWhoCanAct.isEmpty()) return -1
        
        // Ищем первого игрока ПОСЛЕ fromSeat
        val nextPlayers = playersWhoCanAct.filter { it.seat > fromSeat }
        
        return if (nextPlayers.isNotEmpty()) {
            nextPlayers.first().seat
        } else {
            // Если никого после - берем первого (круговой обход)
            playersWhoCanAct.first().seat
        }
    }

    @Synchronized
    private fun endHandAndAwardPot(winnerSeat: Int) {
        Log.i(TAG, "--- РАЗДАЧА ЗАВЕРШЕНА ---")
        autoActionJob?.cancel() // Отменяем любой таймер

        val winner = seatPlayers[winnerSeat]
        if (winner != null) {
            val totalPot = currentPot + seatPlayers.values.sumOf { it.bet }
            Log.i(TAG, "Победитель: ${winner.name} (Место $winnerSeat). Забирает банк: $totalPot")
            seatPlayers[winnerSeat] = winner.copy(stack = winner.stack + totalPot, bet = 0)
            
            // TODO: saveHandHistory(listOf(winnerSeat)) - будет реализовано позже
        } else {
            Log.e(TAG, "Не найден победитель с местом $winnerSeat!")
        }

        // Сбрасываем состояние для следующей раздачи
        currentStage = "WAITING" // Готовы к новой раздаче
        currentPot = 0
        currentToCall = 0
        currentActiveSeat = -1
        lastAggressorSeat = -1
        lastRaiseSize = 0 // Сброс размера последнего рейза
        defaultRoundClosingPlayer = -1
        aggressiveActionOccurredThisRound = false
        currentBoard.clear()

        // Сбросим ставки и карты у всех игроков для следующей раздачи
        seatPlayers.forEach { (seat, player) ->
            seatPlayers[seat] = player.copy(
                cards = emptyList(), 
                folded = false, 
                bet = 0, 
                allIn = false,
                totalPutInPot = 0 // Сброс общей суммы за раздачу
            )
        }

        // broadcastTableState() будет вызван после return из handlePlayerAction
    }

    // ===============================================
    // --- ИСПРАВЛЕНИЕ: endBettingRound (Шаг 7) ---
    // ===============================================
    @Synchronized
    private fun endBettingRound() {
        Log.i(TAG, "--- РАУНД ТОРГОВ ЗАВЕРШЕН (Этап: $currentStage) ---")

        // 1. Собираем ставки в пот (TODO: эта логика понадобится позже)
        var betsThisRound = 0
        seatPlayers.forEach { (seat, player) ->
            betsThisRound += player.bet
            // НЕ СБРАСЫВАЕМ bet здесь, он нужен для Showdown или для расчета totalPot
            // seatPlayers[seat] = player.copy(bet = 0)
        }
        currentPot += betsThisRound // Добавляем ставки раунда к общему поту
        Log.d(TAG, "Ставки раунда ($betsThisRound) добавлены в пот. Новый пот: $currentPot")

        // 2. Сбрасываем переменные для СЛЕДУЮЩЕГО раунда
        currentToCall = 0
        lastAggressorSeat = -1
        lastRaiseSize = 0 // Сброс размера последнего рейза
        aggressiveActionOccurredThisRound = false // <-- СБРОС ФЛАГА
        defaultRoundClosingPlayer = -1 // Будет установлен в dealFlop/Turn/River

        // 3. --- ГЛАВНОЕ: СИГНАЛ ДИЛЕРУ ---
        currentActiveSeat = -1
        autoActionJob?.cancel()
        
        // 4. Проверяем pending stage transitions (если карты были отсканированы во время betting)
        when {
            currentBoard.size == 3 && currentStage == "PREFLOP" -> {
                Log.i(TAG, "✅ Pending FLOP transition triggered (cards scanned during betting)")
                currentStage = "FLOP"
                startBettingRound()
                return  // Early return - startBettingRound уже вызовет broadcastTableState
            }
            currentBoard.size == 4 && currentStage == "FLOP" -> {
                Log.i(TAG, "✅ Pending TURN transition triggered (cards scanned during betting)")
                currentStage = "TURN"
                startBettingRound()
                return
            }
            currentBoard.size == 5 && currentStage == "TURN" -> {
                Log.i(TAG, "✅ Pending RIVER transition triggered (cards scanned during betting)")
                currentStage = "RIVER"
                startBettingRound()
                return
            }
        }

        // 5. Проверяем если RIVER завершён - переход к showdown
        if (currentStage == "RIVER" && currentBoard.size == 5) {
            Log.i(TAG, "RIVER завершён, переход к SHOWDOWN!")
            handleShowdown()
            return
        }
        
        Log.d(TAG, "Ожидание действия от дилера (сканирование следующих карт)...")
        // Ставки будут сброшены в startBettingRound или applyStageTransition при переходе на следующую улицу
    }
    
    /**
     * Автоматический showdown с использованием HandEvaluator.
     * Определяет победителя(ей) и распределяет банк с учётом side pots.
     */
    @Synchronized
    private fun handleShowdown() {
        Log.i(TAG, "=== SHOWDOWN ===")
        Log.i(TAG, "Board: $currentBoard (${currentBoard.size} карт)")
        
        val activePlayers = seatPlayers.values.filter { !it.folded }
        if (activePlayers.isEmpty()) {
            Log.e(TAG, "Showdown: нет активных игроков!")
            return
        }
        
        // Логируем карты каждого активного игрока
        for (player in activePlayers) {
            Log.i(TAG, "Игрок ${player.name} (seat ${player.seat}): cards=${player.cards}")
        }
        
        // Один игрок - автоматическая победа (не должно случиться здесь, но на всякий случай)
        if (activePlayers.size == 1) {
            endHandAndAwardPot(activePlayers[0].seat)
            broadcastTableState()
            return
        }
        
        // Формируем side pots
        val pots = buildSidePots()
        if (pots.isEmpty()) {
            Log.w(TAG, "Showdown: пустой список pots, используем currentPot=$currentPot")
            // Fallback: весь pot победителям
            val showdownPlayers = activePlayers.map { player ->
                HandEvaluator.ShowdownPlayer(player.seat, player.name, player.cards)
            }
            val results = HandEvaluator.determineWinners(showdownPlayers, currentBoard)
            if (results.isNotEmpty()) {
                val winners = results.filter { it.isWinner }
                val winnerSeats = winners.map { it.seat }
                val fallbackPots = listOf(Pot(currentPot, winnerSeats.ifEmpty { activePlayers.map { it.seat } }))
                val winAmounts = distributePotsToWinnersWithAmounts(fallbackPots, results)
                buildShowdownInfo(results, winAmounts)
            } else {
                // Даже если results пустой, создаём fallback showdownInfo
                Log.w(TAG, "Showdown (pots empty): results тоже пустой, создаём fallback")
                val share = currentPot / activePlayers.size
                val fallbackShowdownInfo = activePlayers.mapIndexed { index, player ->
                    val isFirst = index == 0
                    val winAmount = if (isFirst) share + (currentPot % activePlayers.size) else share
                    seatPlayers[player.seat] = player.copy(stack = player.stack + winAmount)
                    ShowdownInfo(
                        seat = player.seat,
                        playerName = player.name,
                        holeCards = player.cards,
                        bestFiveCards = emptyList(),
                        combinationName = "No evaluation",
                        isWinner = isFirst,
                        winAmount = winAmount
                    )
                }
                currentShowdownInfo = fallbackShowdownInfo
            }
            currentStage = "SHOWDOWN"
            broadcastTableState()
            return
        }
        
        // Оцениваем руки всех активных игроков
        val showdownPlayers = activePlayers.map { player ->
            HandEvaluator.ShowdownPlayer(player.seat, player.name, player.cards)
        }
        val results = HandEvaluator.determineWinners(showdownPlayers, currentBoard)
        
        if (results.isEmpty()) {
            Log.e(TAG, "Showdown: не удалось оценить руки! Создаём fallback showdownInfo.")
            // Fallback: делим pot поровну между активными игроками
            val share = currentPot / activePlayers.size
            val fallbackShowdownInfo = activePlayers.mapIndexed { index, player ->
                val isFirst = index == 0
                val winAmount = if (isFirst) share + (currentPot % activePlayers.size) else share
                // Добавляем стек победителю
                seatPlayers[player.seat] = player.copy(stack = player.stack + winAmount)
                ShowdownInfo(
                    seat = player.seat,
                    playerName = player.name,
                    holeCards = player.cards,
                    bestFiveCards = emptyList(),
                    combinationName = "No evaluation",
                    isWinner = isFirst,  // Первый игрок побеждает при fallback
                    winAmount = winAmount
                )
            }
            currentShowdownInfo = fallbackShowdownInfo
            currentStage = "SHOWDOWN"
            broadcastTableState()
            return
        }
        
        // Логируем результаты
        for (result in results) {
            val winnerMark = if (result.isWinner) "🏆 WINNER" else ""
            Log.i(TAG, "Seat ${result.seat} (${result.playerName}): ${result.handResult.description} $winnerMark")
        }
        
        // Распределяем каждый pot среди eligible победителей и получаем суммы выигрышей
        val winAmounts = distributePotsToWinnersWithAmounts(pots, results)
        
        // Создаём showdownInfo для broadcast
        buildShowdownInfo(results, winAmounts)
        
        // Переход к SHOWDOWN
        currentStage = "SHOWDOWN"
        broadcastTableState()
        // Дилер нажмёт "New Hand" вручную после просмотра результатов
    }
    
    /**
     * Конвертирует Card обратно в строковый формат (например "sA" для Ace of Spades)
     */
    private fun cardToString(card: com.example.pokerdealer.engine.Card): String {
        val suitChar = when (card.suit) {
            com.example.pokerdealer.engine.Suit.SPADES -> "s"
            com.example.pokerdealer.engine.Suit.HEARTS -> "h"
            com.example.pokerdealer.engine.Suit.DIAMONDS -> "d"
            com.example.pokerdealer.engine.Suit.CLUBS -> "c"
        }
        val rankChar = when (card.rank) {
            com.example.pokerdealer.engine.Rank.ACE -> "a"
            com.example.pokerdealer.engine.Rank.KING -> "k"
            com.example.pokerdealer.engine.Rank.QUEEN -> "q"
            com.example.pokerdealer.engine.Rank.JACK -> "j"
            com.example.pokerdealer.engine.Rank.TEN -> "t"
            com.example.pokerdealer.engine.Rank.NINE -> "9"
            com.example.pokerdealer.engine.Rank.EIGHT -> "8"
            com.example.pokerdealer.engine.Rank.SEVEN -> "7"
            com.example.pokerdealer.engine.Rank.SIX -> "6"
            com.example.pokerdealer.engine.Rank.FIVE -> "5"
            com.example.pokerdealer.engine.Rank.FOUR -> "4"
            com.example.pokerdealer.engine.Rank.THREE -> "3"
            com.example.pokerdealer.engine.Rank.TWO -> "2"
        }
        return "$suitChar$rankChar"
    }
    
    /**
     * Создаёт ShowdownInfo для всех игроков и сохраняет в currentShowdownInfo
     */
    private fun buildShowdownInfo(
        results: List<HandEvaluator.ShowdownResult>,
        winAmounts: Map<Int, Int>
    ) {
        val showdownInfoList = results.map { result ->
            val player = seatPlayers[result.seat]
            ShowdownInfo(
                seat = result.seat,
                playerName = result.playerName,
                holeCards = player?.cards ?: emptyList(),  // Отсканированные карты игрока
                bestFiveCards = result.handResult.bestCards.map { cardToString(it) },  // 5 лучших карт
                combinationName = result.handResult.description,  // Название комбинации
                isWinner = result.isWinner,
                winAmount = winAmounts[result.seat] ?: 0
            )
        }
        currentShowdownInfo = showdownInfoList
        
        // Логируем showdown info
        for (info in showdownInfoList) {
            Log.i(TAG, "ShowdownInfo: Seat ${info.seat} (${info.playerName}): " +
                    "cards=${info.holeCards}, combo=${info.combinationName}, " +
                    "isWinner=${info.isWinner}, winAmount=${info.winAmount}")
        }
    }
    
    /**
     * Распределяет pot'ы между победителями и возвращает суммы выигрышей по seat'ам
     */
    private fun distributePotsToWinnersWithAmounts(
        pots: List<Pot>, 
        results: List<HandEvaluator.ShowdownResult>
    ): Map<Int, Int> {
        val winAmounts = mutableMapOf<Int, Int>()
        
        for (pot in pots) {
            // Находим победителей среди eligible игроков этого pot
            val eligibleResults = results.filter { it.seat in pot.eligibleSeats }
            if (eligibleResults.isEmpty()) continue
            
            val bestHand = eligibleResults.maxByOrNull { it.handResult }?.handResult ?: continue
            val potWinners = eligibleResults.filter { it.handResult.compareTo(bestHand) == 0 }
            
            if (potWinners.isEmpty()) continue
            
            // Делим pot между победителями
            val sharePerWinner = pot.amount / potWinners.size
            val remainder = pot.amount % potWinners.size
            
            for ((index, winner) in potWinners.withIndex()) {
                val player = seatPlayers[winner.seat] ?: continue
                val bonus = if (index == 0) remainder else 0 // Остаток первому победителю
                val winnings = sharePerWinner + bonus
                
                seatPlayers[winner.seat] = player.copy(stack = player.stack + winnings)
                winAmounts[winner.seat] = (winAmounts[winner.seat] ?: 0) + winnings
                Log.i(TAG, "🏆 ${winner.playerName} (Seat ${winner.seat}) выигрывает $winnings из pot (${winner.handResult.description})")
            }
        }
        
        return winAmounts
    }
    
    private fun resetForNewHand() {
        Log.i(TAG, "--- СБРОС ДЛЯ НОВОЙ РАЗДАЧИ ---")
        currentStage = "WAITING"
        currentPot = 0
        currentToCall = 0
        currentActiveSeat = -1
        lastAggressorSeat = -1
        lastRaiseSize = 0
        defaultRoundClosingPlayer = -1
        aggressiveActionOccurredThisRound = false
        currentBoard.clear()
        sidePots.clear()
        playerHasActed.clear()
        currentShowdownInfo = null  // Очищаем showdown info для новой раздачи
        
        // Сбрасываем состояние игроков
        seatPlayers.forEach { (seat, player) ->
            seatPlayers[seat] = player.copy(
                cards = emptyList(),
                folded = false,
                bet = 0,
                allIn = false,
                totalPutInPot = 0
            )
        }
    }
    
    /**
     * Проверяет количество игроков и сбрасывает стол если игроков < 2 и игра идёт
     */
    @Synchronized
    private fun checkAndResetTableIfNeeded() {
        val activePlayerCount = seatPlayers.size
        if (activePlayerCount < 2 && currentStage != "WAITING") {
            Log.i(TAG, "🔄 Игроков < 2 ($activePlayerCount), сбрасываем стол автоматически")
            autoActionJob?.cancel()
            resetForNewHand()
        }
    }
    
    /**
     * Формирует main pot и side pots на основе totalPutInPot каждого игрока.
     * Алгоритм из документации:
     * 1. Сортируем игроков по totalPutInPot по возрастанию
     * 2. Идём по списку и "срезаем" слои ставок
     * 3. Каждый слой = отдельный pot с eligible игроками
     * 
     * TODO: Интегрировать в showdown когда будет реализован оценщик комбинаций.
     * Сейчас дилер вручную выбирает победителя через UI.
     */
    fun buildSidePots(): List<Pot> {
        val pots = mutableListOf<Pot>()
        
        // Получаем активных игроков (не фолднувших) с их totalPutInPot
        val activePlayers = seatPlayers.values
            .filter { !it.folded && it.totalPutInPot > 0 }
            .sortedBy { it.totalPutInPot }
        
        if (activePlayers.isEmpty()) {
            Log.w(TAG, "buildSidePots: Нет активных игроков")
            return pots
        }
        
        var previousLevel = 0
        
        for (i in activePlayers.indices) {
            val currentLevel = activePlayers[i].totalPutInPot
            
            // Пропускаем если уровень такой же как предыдущий
            if (currentLevel == previousLevel) continue
            
            // Считаем сумму для этого pot слоя
            var potAmount = 0
            val eligibleSeats = mutableListOf<Int>()
            
            for (player in activePlayers) {
                if (player.totalPutInPot >= currentLevel) {
                    // Игрок вносит разницу между уровнями
                    potAmount += (currentLevel - previousLevel)
                    eligibleSeats.add(player.seat)
                }
            }
            
            if (potAmount > 0) {
                pots.add(Pot(potAmount, eligibleSeats.toList()))
                Log.d(TAG, "buildSidePots: Pot ${pots.size} = $potAmount, eligible seats: $eligibleSeats")
            }
            
            previousLevel = currentLevel
        }
        
        Log.i(TAG, "buildSidePots: Сформировано ${pots.size} pot(s), total = ${pots.sumOf { it.amount }}")
        return pots
    }

    private fun getNextActiveSeat(fromSeat: Int, players: List<NetPlayer>): Int {
        if (players.isEmpty()) return -1
        
        val sortedPlayers = players.sortedBy { it.seat }
        val nextPlayers = sortedPlayers.filter { it.seat > fromSeat }
        
        return if (nextPlayers.isNotEmpty()) {
            nextPlayers.first().seat
        } else {
            sortedPlayers.first().seat
        }
    }

    private fun findFirstPlayerToAct(activePlayers: List<NetPlayer>): Int {
        if (activePlayers.isEmpty()) return -1
        
        return when (currentStage) {
            "PREFLOP" -> {
                if (activePlayers.size == 2) {
                    dealerSeat
                } else {
                    val sbSeat = getNextActiveSeat(dealerSeat, activePlayers)
                    val bbSeat = getNextActiveSeat(sbSeat, activePlayers)
                    getNextActiveSeat(bbSeat, activePlayers)
                }
            }
            "FLOP", "TURN", "RIVER" -> {
                getNextActiveSeat(dealerSeat, activePlayers)
            }
            else -> activePlayers.firstOrNull()?.seat ?: -1
        }
    }

    private fun findLastPlayerToAct(activePlayers: List<NetPlayer>): Int {
        if (activePlayers.isEmpty()) return -1
        
        return when (currentStage) {
            "PREFLOP" -> {
                val sbSeat = getNextActiveSeat(dealerSeat, activePlayers)
                getNextActiveSeat(sbSeat, activePlayers)
            }
            "FLOP", "TURN", "RIVER" -> {
                dealerSeat
            }
            else -> activePlayers.lastOrNull()?.seat ?: -1
        }
    }

    // ===============================================
    // --- ИСПРАВЛЕНИЕ: dealFlop/Turn/River (Шаг 7) ---
    // ===============================================
    @Synchronized
    fun dealFlop() {
        if (currentStage != "PREFLOP" || currentActiveSeat != -1) {
            Log.w(TAG, "Нельзя сдать флоп. Stage=$currentStage, Active=$currentActiveSeat")
            return
        }
        Log.i(TAG, "ДИЛЕР: Сдача ФЛОПА...")
        currentStage = "FLOP"
        currentBoard.add(drawCard()) // Карта 1
        currentBoard.add(drawCard()) // Карта 2
        currentBoard.add(drawCard()) // Карта 3
        Log.i(TAG, "Карты на флопе: $currentBoard")

        // --- ВАЖНО: Сброс ставок для новой улицы ---
        seatPlayers.forEach { (seat, player) ->
            seatPlayers[seat] = player.copy(bet = 0)
        }
        
        currentToCall = 0
        aggressiveActionOccurredThisRound = false
        
        // --- ВАЖНО: Сброс playerHasActed для нового раунда ---
        playerHasActed.clear()
        
        val activePlayers = seatPlayers.values.toList()
            .filter { !it.folded && it.stack > 0 }
            .sortedBy { it.seat }
        
        activePlayers.forEach { playerHasActed[it.seat] = false }
        Log.d(TAG, "dealFlop: playerHasActed сброшен: $playerHasActed")

        currentActiveSeat = findFirstPlayerToAct(activePlayers)
        if (currentActiveSeat == -1) {
            Log.w(TAG, "Нет активных игроков для хода на флопе.")
            endBettingRound() // Сразу завершаем раунд
        } else {
            // На постфлопе раунд закрывает последний игрок (Button)
            defaultRoundClosingPlayer = findLastPlayerToAct(activePlayers)
            lastAggressorSeat = defaultRoundClosingPlayer // По умолчанию агрессор - он же
            startAutoActionTimer(currentActiveSeat) // Запускаем таймер
        }
        broadcastTableState()
    }

    @Synchronized
    fun dealTurn() {
        if (currentStage != "FLOP" || currentActiveSeat != -1) {
            Log.w(TAG, "Нельзя сдать тёрн. Stage=$currentStage, Active=$currentActiveSeat")
            return
        }
        Log.i(TAG, "ДИЛЕР: Сдача ТЁРНА...")
        currentStage = "TURN"
        currentBoard.add(drawCard()) // Карта 4
        Log.i(TAG, "Карта на тёрне: ${currentBoard.last()}")

        // --- ВАЖНО: Сброс ставок для новой улицы ---
        seatPlayers.forEach { (seat, player) ->
            seatPlayers[seat] = player.copy(bet = 0)
        }
        
        currentToCall = 0
        aggressiveActionOccurredThisRound = false
        
        // --- ВАЖНО: Сброс playerHasActed для нового раунда ---
        playerHasActed.clear()
        
        val activePlayers = seatPlayers.values.toList()
            .filter { !it.folded && it.stack > 0 }
            .sortedBy { it.seat }
        
        activePlayers.forEach { playerHasActed[it.seat] = false }
        Log.d(TAG, "dealTurn: playerHasActed сброшен: $playerHasActed")

        currentActiveSeat = findFirstPlayerToAct(activePlayers)
        if (currentActiveSeat == -1) {
            endBettingRound()
        } else {
            defaultRoundClosingPlayer = findLastPlayerToAct(activePlayers)
            lastAggressorSeat = defaultRoundClosingPlayer
            startAutoActionTimer(currentActiveSeat)
        }
        broadcastTableState()
    }

    @Synchronized
    fun dealRiver() {
        if (currentStage != "TURN" || currentActiveSeat != -1) {
            Log.w(TAG, "Нельзя сдать ривер. Stage=$currentStage, Active=$currentActiveSeat")
            return
        }
        Log.i(TAG, "ДИЛЕР: Сдача РИВЕРА...")
        currentStage = "RIVER"
        currentBoard.add(drawCard()) // Карта 5
        Log.i(TAG, "Карта на ривере: ${currentBoard.last()}")

        // --- ВАЖНО: Сброс ставок для новой улицы ---
        seatPlayers.forEach { (seat, player) ->
            seatPlayers[seat] = player.copy(bet = 0)
        }
        
        currentToCall = 0
        aggressiveActionOccurredThisRound = false
        
        // --- ВАЖНО: Сброс playerHasActed для нового раунда ---
        playerHasActed.clear()
        
        val activePlayers = seatPlayers.values.toList()
            .filter { !it.folded && it.stack > 0 }
            .sortedBy { it.seat }
        
        activePlayers.forEach { playerHasActed[it.seat] = false }
        Log.d(TAG, "dealRiver: playerHasActed сброшен: $playerHasActed")

        currentActiveSeat = findFirstPlayerToAct(activePlayers)
        if (currentActiveSeat == -1) {
            Log.w(TAG, "Нет активных игроков для хода на ривере.")
            endBettingRound()
        } else {
            defaultRoundClosingPlayer = findLastPlayerToAct(activePlayers)
            lastAggressorSeat = defaultRoundClosingPlayer
            startAutoActionTimer(currentActiveSeat)
        }
        broadcastTableState()
    }

    @Synchronized
    fun dealFlop(cardCodes: List<String>?) {
        if (cardCodes == null) {
            dealFlop()
            return
        }
        
        if (cardCodes.size != 3) {
            Log.w(TAG, "dealFlop: Требуется 3 карты, получено ${cardCodes.size}")
            return
        }
        
        if (currentStage != "PREFLOP" || currentActiveSeat != -1) {
            Log.w(TAG, "Нельзя сдать флоп. Stage=$currentStage, Active=$currentActiveSeat")
            return
        }
        
        Log.i(TAG, "ДИЛЕР: Сдача ФЛОПА с отсканированными картами: $cardCodes")
        currentStage = "FLOP"
        cardCodes.forEach { code ->
            currentDeck.remove(code)
            currentBoard.add(code)
        }
        Log.i(TAG, "Карты на флопе: $currentBoard")

        // --- ВАЖНО: Сброс ставок для новой улицы ---
        seatPlayers.forEach { (seat, player) ->
            seatPlayers[seat] = player.copy(bet = 0)
        }
        
        currentToCall = 0
        aggressiveActionOccurredThisRound = false
        
        // --- ВАЖНО: Сброс playerHasActed для нового раунда ---
        playerHasActed.clear()
        
        val activePlayers = seatPlayers.values.toList()
            .filter { !it.folded && it.stack > 0 }
            .sortedBy { it.seat }
        
        activePlayers.forEach { playerHasActed[it.seat] = false }
        Log.d(TAG, "dealFlop: playerHasActed сброшен: $playerHasActed")

        currentActiveSeat = findFirstPlayerToAct(activePlayers)
        if (currentActiveSeat == -1) {
            Log.w(TAG, "Нет активных игроков для хода на флопе.")
            endBettingRound()
        } else {
            defaultRoundClosingPlayer = findLastPlayerToAct(activePlayers)
            lastAggressorSeat = defaultRoundClosingPlayer
            startAutoActionTimer(currentActiveSeat)
        }
        broadcastTableState()
    }

    @Synchronized
    fun dealTurn(cardCode: String?) {
        if (cardCode == null) {
            dealTurn()
            return
        }
        
        if (currentStage != "FLOP" || currentActiveSeat != -1) {
            Log.w(TAG, "Нельзя сдать тёрн. Stage=$currentStage, Active=$currentActiveSeat")
            return
        }
        
        Log.i(TAG, "ДИЛЕР: Сдача ТЁРНА с отсканированной картой: $cardCode")
        currentStage = "TURN"
        currentDeck.remove(cardCode)
        currentBoard.add(cardCode)
        Log.i(TAG, "Карта на тёрне: ${currentBoard.last()}")

        // --- ВАЖНО: Сброс ставок для новой улицы ---
        seatPlayers.forEach { (seat, player) ->
            seatPlayers[seat] = player.copy(bet = 0)
        }
        
        currentToCall = 0
        aggressiveActionOccurredThisRound = false
        
        // --- ВАЖНО: Сброс playerHasActed для нового раунда ---
        playerHasActed.clear()
        
        val activePlayers = seatPlayers.values.toList()
            .filter { !it.folded && it.stack > 0 }
            .sortedBy { it.seat }
        
        activePlayers.forEach { playerHasActed[it.seat] = false }
        Log.d(TAG, "dealTurn: playerHasActed сброшен: $playerHasActed")

        currentActiveSeat = findFirstPlayerToAct(activePlayers)
        if (currentActiveSeat == -1) {
            endBettingRound()
        } else {
            defaultRoundClosingPlayer = findLastPlayerToAct(activePlayers)
            lastAggressorSeat = defaultRoundClosingPlayer
            startAutoActionTimer(currentActiveSeat)
        }
        broadcastTableState()
    }

    @Synchronized
    fun dealRiver(cardCode: String?) {
        if (cardCode == null) {
            dealRiver()
            return
        }
        
        if (currentStage != "TURN" || currentActiveSeat != -1) {
            Log.w(TAG, "Нельзя сдать ривер. Stage=$currentStage, Active=$currentActiveSeat")
            return
        }
        
        Log.i(TAG, "ДИЛЕР: Сдача РИВЕРА с отсканированной картой: $cardCode")
        currentStage = "RIVER"
        currentDeck.remove(cardCode)
        currentBoard.add(cardCode)
        Log.i(TAG, "Карта на ривере: ${currentBoard.last()}")

        // --- ВАЖНО: Сброс ставок для новой улицы ---
        seatPlayers.forEach { (seat, player) ->
            seatPlayers[seat] = player.copy(bet = 0)
        }
        
        currentToCall = 0
        aggressiveActionOccurredThisRound = false
        
        // --- ВАЖНО: Сброс playerHasActed для нового раунда ---
        playerHasActed.clear()
        
        val activePlayers = seatPlayers.values.toList()
            .filter { !it.folded && it.stack > 0 }
            .sortedBy { it.seat }
        
        activePlayers.forEach { playerHasActed[it.seat] = false }
        Log.d(TAG, "dealRiver: playerHasActed сброшен: $playerHasActed")

        currentActiveSeat = findFirstPlayerToAct(activePlayers)
        if (currentActiveSeat == -1) {
            endBettingRound()
        } else {
            defaultRoundClosingPlayer = findLastPlayerToAct(activePlayers)
            lastAggressorSeat = defaultRoundClosingPlayer
            startAutoActionTimer(currentActiveSeat)
        }
        broadcastTableState()
    }

    @Synchronized
    fun dealBoardCards(cardCodes: List<String>) {
        if (cardCodes.isEmpty()) return
        
        // Добавляем каждую карту на доску (если её там еще нет)
        cardCodes.forEach { code ->
            if (code !in currentBoard) {
                currentDeck.remove(code)
                currentBoard.add(code)
                Log.d(TAG, "📍 Карта добавлена на доску: $code (всего: ${currentBoard.size})")
            }
        }
        
        // Определяем target stage по количеству карт
        val targetStage = when {
            currentBoard.size >= 5 -> "RIVER"
            currentBoard.size >= 4 -> "TURN"
            currentBoard.size >= 3 -> "FLOP"
            else -> null
        }
        
        // Проверяем нужен ли stage transition
        if (targetStage != null && targetStage != currentStage) {
            if (currentActiveSeat == -1) {
                // Betting round закончен - применяем transition сразу
                applyStageTransition(targetStage)
            } else {
                // Betting round активен - откладываем transition
                pendingStageTransition = targetStage
                Log.w(TAG, "⏳ Stage transition отложен ($targetStage), ждем окончания betting round")
                broadcastTableState()
            }
        } else {
            broadcastTableState()
        }
    }

    private fun applyStageTransition(targetStage: String) {
        currentStage = targetStage
        pendingStageTransition = null
        
        Log.i(TAG, "✅ Stage transition: $targetStage")
        
        currentToCall = 0
        lastRaiseSize = 0 // Сброс размера последнего рейза
        aggressiveActionOccurredThisRound = false
        
        // --- ВАЖНО: Сброс ставок всех игроков для новой улицы ---
        seatPlayers.forEach { (seat, player) ->
            seatPlayers[seat] = player.copy(bet = 0)
        }
        Log.d(TAG, "applyStageTransition: Ставки всех игроков обнулены")
        
        // --- ВАЖНО: Сброс трекинга "кто походил" для нового раунда ---
        playerHasActed.clear()
        
        val activePlayers = seatPlayers.values.toList()
            .filter { !it.folded && it.stack > 0 }
            .sortedBy { it.seat }
        
        // Инициализируем для всех активных игроков
        activePlayers.forEach { playerHasActed[it.seat] = false }
        Log.d(TAG, "applyStageTransition: playerHasActed сброшен: $playerHasActed")
        
        currentActiveSeat = findFirstPlayerToAct(activePlayers)
        if (currentActiveSeat == -1) {
            Log.w(TAG, "Нет активных игроков для betting round на $targetStage")
            endBettingRound()
        } else {
            defaultRoundClosingPlayer = findLastPlayerToAct(activePlayers)
            lastAggressorSeat = defaultRoundClosingPlayer
            startAutoActionTimer(currentActiveSeat)
            Log.d(TAG, "Betting round начат на $targetStage, ход игрока $currentActiveSeat")
        }
        
        broadcastTableState()
    }
    
    /**
     * Начало нового раунда торгов (после флопа/терна/ривера)
     */
    private fun startBettingRound() {
        currentToCall = 0
        lastRaiseSize = 0 // Сброс размера последнего рейза
        aggressiveActionOccurredThisRound = false
        
        // --- ВАЖНО: Сброс ставок всех игроков для новой улицы ---
        seatPlayers.forEach { (seat, player) ->
            seatPlayers[seat] = player.copy(bet = 0)
        }
        Log.d(TAG, "startBettingRound: Ставки всех игроков обнулены")
        
        // --- Сброс трекинга "кто походил" для нового раунда ---
        playerHasActed.clear()
        
        val activePlayers = seatPlayers.values.toList()
            .filter { !it.folded && it.stack > 0 }
            .sortedBy { it.seat }
        
        // Инициализируем для всех активных игроков
        activePlayers.forEach { playerHasActed[it.seat] = false }
        Log.d(TAG, "startBettingRound: playerHasActed сброшен: $playerHasActed")
        
        currentActiveSeat = findFirstPlayerToAct(activePlayers)
        if (currentActiveSeat == -1) {
            Log.w(TAG, "Нет активных игроков для betting round")
            endBettingRound()
        } else {
            defaultRoundClosingPlayer = findLastPlayerToAct(activePlayers)
            lastAggressorSeat = defaultRoundClosingPlayer
            startAutoActionTimer(currentActiveSeat)
            Log.d(TAG, "Betting round начат, ход игрока на месте $currentActiveSeat")
        }
    }

    @Synchronized
    fun newHand() {
        Log.d(TAG, "Вызов newHand() (сброс стола)")
        newHandInternal()
        broadcastTableState()
    }
    
    /**
     * Принудительный showdown - вызывается дилером по кнопке после RIVER
     */
    @Synchronized
    fun forceShowdown() {
        Log.d(TAG, "Вызов forceShowdown() - принудительный showdown")
        handleShowdown()
    }

    private fun newHandInternal() {
        currentStage = "WAITING"
        currentPot = 0
        currentToCall = 0
        currentActiveSeat = -1
        lastAggressorSeat = -1
        lastRaiseSize = 0 // Сброс размера последнего рейза
        defaultRoundClosingPlayer = -1
        aggressiveActionOccurredThisRound = false
        currentSbSeat = -1
        currentBbSeat = -1
        playerHasActed.clear() // Сброс трекинга
        currentBoard.clear() // Очищаем доску
        currentDeck.clear() // Очищаем старую колоду
        currentDeck.addAll(createShuffledDeck()) // Создаем и тасуем новую
        handActions.clear() // Очищаем историю действий
        startingStacks.clear() // Очищаем начальные стеки

        // Сбрасываем все данные игроков для новой раздачи
        seatPlayers.forEach { (seat, player) ->
            seatPlayers[seat] = player.copy(
                cards = emptyList(), 
                folded = false, 
                bet = 0, 
                allIn = false,
                totalPutInPot = 0, // Сброс общей суммы за раздачу
                frontChips = 0 // Сброс фишек перед игроком
            )
        }
    }

    // --- approve/decline (без изменений) ---
    @Synchronized
    fun approveRequest(req: JoinRequest, approvedStack: Int = req.stack) {
        val writer = pending.remove(req.id)
        if (writer == null) {
            Log.w(TAG, "Не удалось одобрить '${req.name}', writer не найден.")
            return
        }
        val seat = firstFreeSeat()
        if (seat == null) {
            Log.w(TAG, "Нет свободных мест для '${req.name}'.")
            val response = NetModels.encode(JoinDeclined("Sorry, the table is full."))
            try {
                writer.write(response)
                writer.write("\n")
                writer.flush()
                writer.close()
            } catch (e: Exception) {
                Log.w(TAG, "Не удалось отправить JoinDeclined (full) игроку ${req.name}", e)
            }
            return
        }
        Log.i(TAG, "Игрок '${req.name}' одобрен с суммой $approvedStack. Садится на место $seat.")
        val newPlayer = NetPlayer(seat, req.name, approvedStack)
        approved[seat] = writer
        writerToSeat[writer] = seat
        seatPlayers[seat] = newPlayer
        playerInfoMap[seat] = PlayerInfo(initialStack = approvedStack, joinTimeMillis = System.currentTimeMillis())
        val state = currentState()
        val approvalMsg = JoinApproved(seat, state)
        val response = NetModels.encode(approvalMsg)

        scope.launch {
            if (!sendMessage(writer, response)) {
                Log.w(TAG, "Не удалось отправить JoinApproved игроку ${req.name}")
            }
            broadcastTableState()
        }
    }

    @Synchronized
    fun declineRequest(req: JoinRequest) {
        val writer = pending.remove(req.id)
        if (writer == null) {
            Log.w(TAG, "Не удалось отклонить '${req.name}', writer не найден.")
            return
        }
        Log.i(TAG, "Игрок '${req.name}' отклонен.")
        val response = NetModels.encode(JoinDeclined("The dealer rejected your request."))
        try {
            writer.write(response)
            writer.write("\n")
            writer.flush()
            writer.close()
        } catch (e: Exception) {
            Log.w(TAG, "Не удалось отправить JoinDeclined (rejected) игроку ${req.name}", e)
        }
    }

    private fun firstFreeSeat(): Int? {
        for (i in 0..6) {
            if (!seatPlayers.containsKey(i)) {
                return i
            }
        }
        return null
    }

    @Synchronized
    fun approveStackRequest(requestId: String, approvedAmount: Int): Boolean {
        val stackReq = pendingStackRequests.remove(requestId) ?: return false
        val player = seatPlayers[stackReq.seat] ?: return false
        
        val newStack = player.stack + approvedAmount
        seatPlayers[stackReq.seat] = player.copy(stack = newStack)
        
        Log.i(TAG, "✅ Запрос на пополнение от '${stackReq.playerName}' одобрен. +${approvedAmount}, новый стек: $newStack")
        
        scope.launch {
            val writer = approved[stackReq.seat]
            if (writer != null) {
                sendMessage(writer, WireJson.addStackApproval(true, newStack))
            }
            
            broadcastStackUpdate(stackReq.seat, stackReq.playerName, newStack, approvedAmount, "dealer")
            delay(100)
            broadcastTableState()
        }
        
        return true
    }
    
    @Synchronized
    fun declineStackRequest(requestId: String): Boolean {
        val stackReq = pendingStackRequests.remove(requestId) ?: return false
        val player = seatPlayers[stackReq.seat] ?: return false
        
        Log.i(TAG, "❌ Запрос на пополнение от '${stackReq.playerName}' отклонён")
        
        val writer = approved[stackReq.seat]
        if (writer != null) {
            scope.launch {
                sendMessage(writer, WireJson.addStackApproval(false, player.stack))
            }
        }
        
        return true
    }
    
    @Synchronized
    fun addStackManually(seat: Int, amount: Int): Boolean {
        val player = seatPlayers[seat] ?: return false
        
        val newStack = player.stack + amount
        seatPlayers[seat] = player.copy(stack = newStack)
        
        Log.i(TAG, "💰 Дилер добавил стек игроку '${player.name}': +${amount}, новый стек: $newStack")
        
        scope.launch {
            broadcastStackUpdate(seat, player.name, newStack, amount, "dealer_manual")
            delay(100)
            broadcastTableState()
        }
        
        return true
    }
    
    private fun broadcastStackUpdate(seat: Int, playerName: String, newStack: Int, addedAmount: Int, initiator: String) {
        val msg = WireJson.stackUpdated(seat, playerName, newStack, addedAmount, initiator)
        broadcastMessage(msg)
    }
    
    // --- TIP SYSTEM ---
    @Synchronized
    fun approveTipRequest(tipId: String, approvedAmount: Int? = null): Boolean {
        val pendingTip = pendingTipRequests[tipId] ?: run {
            Log.w(TAG, "🎁 Tip request $tipId не найден")
            return false
        }
        
        val seat = pendingTip.seat
        val playerName = pendingTip.playerName
        val amount = approvedAmount ?: pendingTip.request.amount
        
        val player = seatPlayers[seat] ?: run {
            Log.w(TAG, "🎁 Игрок на месте $seat не найден")
            pendingTipRequests.remove(tipId)
            // Notify player about failure
            approved[seat]?.let { writer ->
                scope.launch {
                    val msg = """{"type":"tip_approved","approved":false,"amount":0,"reason":"player_not_found"}"""
                    sendMessage(writer, msg)
                }
            }
            return false
        }
        
        // Проверяем что у игрока достаточно фишек
        if (player.stack < amount) {
            Log.w(TAG, "🎁 TIP отклонён: у игрока '$playerName' недостаточно фишек (stack=${player.stack}, tip=$amount)")
            pendingTipRequests.remove(tipId)
            // Notify player about insufficient funds
            approved[seat]?.let { writer ->
                scope.launch {
                    val msg = """{"type":"tip_approved","approved":false,"amount":0,"reason":"insufficient_funds"}"""
                    sendMessage(writer, msg)
                }
            }
            return false
        }
        
        // Validation passed - now remove from pending
        pendingTipRequests.remove(tipId)
        
        // Вычитаем tip из стека игрока
        val newStack = player.stack - amount
        seatPlayers[seat] = player.copy(stack = newStack)
        
        // Добавляем к общей сумме tips (AtomicInteger для потокобезопасности)
        val newTotal = totalTips.addAndGet(amount)
        
        Log.i(TAG, "🎁 TIP принят от '$playerName': $amount. Новый стек: $newStack. Общие tips: $newTotal")
        
        // Уведомляем UI дилера
        callbacks?.onTipApproved(playerName, amount, newTotal)
        
        // Отправляем подтверждение игроку
        val writer = approved[seat]
        if (writer != null) {
            scope.launch {
                val msg = """{"type":"tip_approved","approved":true,"amount":$amount,"totalTips":$newTotal}"""
                sendMessage(writer, msg)
            }
        }
        
        // Обновляем table state для всех
        scope.launch {
            broadcastTableState()
        }
        
        return true
    }
    
    @Synchronized
    fun declineTipRequest(tipId: String): Boolean {
        val pendingTip = pendingTipRequests.remove(tipId) ?: run {
            Log.w(TAG, "🎁 Tip request $tipId не найден для отклонения")
            return false
        }
        
        Log.d(TAG, "🎁 Tip request от '${pendingTip.playerName}' отклонён")
        
        // Отправляем отказ игроку
        val writer = approved[pendingTip.seat]
        if (writer != null) {
            scope.launch {
                val msg = """{"type":"tip_approved","approved":false,"amount":0}"""
                sendMessage(writer, msg)
            }
        }
        
        return true
    }
    
    fun getTotalTips(): Int = totalTips.get()
    
    fun resetTips() {
        totalTips.set(0)
        pendingTipRequests.clear()
        Log.d(TAG, "🎁 Tips сброшены")
    }
    
    // --- PLAYER INFO & KICK ---
    fun getPlayerInfo(seat: Int): PlayerInfo? = playerInfoMap[seat]
    
    fun getPlayerBySeat(seat: Int): NetPlayer? = seatPlayers[seat]
    
    @Synchronized
    fun kickPlayer(seat: Int): Boolean {
        val player = seatPlayers.remove(seat) ?: run {
            Log.w(TAG, "👢 Игрок на месте $seat не найден для удаления")
            return false
        }
        
        Log.i(TAG, "👢 Игрок '${player.name}' (seat $seat) удалён дилером")
        
        // Удаляем из всех структур
        playerInfoMap.remove(seat)
        
        val writer = approved.remove(seat)
        if (writer != null) {
            writerToSeat.remove(writer)
            // Отправляем сообщение игроку что его кикнули
            scope.launch {
                val msg = """{"type":"kicked","reason":"Dealer removed you from the table"}"""
                sendMessage(writer, msg)
                try { writer.close() } catch (_: Exception) {}
            }
        }
        
        // Если игроков меньше 2 и игра идёт - сбросить стол
        checkAndResetTableIfNeeded()
        
        // Обновляем состояние для всех
        scope.launch {
            broadcastTableState()
        }
        
        return true
    }

    private suspend fun sendMessage(w: BufferedWriter, msg: String): Boolean = try { w.write(msg); w.write("\n"); w.flush(); true } catch (_: Exception) { false }
    private fun broadcastMessage(msg: String, exclude: BufferedWriter? = null) = scope.launch { approved.values.forEach { if (it != exclude) sendMessage(it, msg) } }
    override fun close() { runCatching { server?.close() }; job?.cancel() }
}