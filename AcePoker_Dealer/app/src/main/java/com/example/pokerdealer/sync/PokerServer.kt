package com.example.pokerdealer.sync

import android.util.Log
import com.example.pokerdealer.data.Player // Убедитесь, что Player находится здесь
import com.example.pokerdealer.engine.GameEngine
import com.example.pokerdealer.engine.GameStage
import kotlinx.coroutines.*
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class PokerServer(private val port: Int = 49377, private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)) : AutoCloseable {

    interface DealerCallbacks {
        fun onJoinRequest(req: JoinRequest)
        fun onTableState(state: NetState)
    }

    companion object { private const val TAG = "PokerServer" }

    var callbacks: DealerCallbacks? = null
    private var job: Job? = null
    private var server: ServerSocket? = null
    private val pending = ConcurrentHashMap<String, BufferedWriter>()
    private val approved = ConcurrentHashMap<Int, BufferedWriter>()
    private val writerToSeat = ConcurrentHashMap<BufferedWriter, Int>()
    private val seatPlayers = ConcurrentHashMap<Int, NetPlayer>()

    // --- Управляем состоянием сами ---
    private var currentStage: String = "WAITING"
    private var currentPot: Int = 0
    private var currentToCall: Int = 0
    private var currentActiveSeat: Int = -1
    private val currentBoard = mutableListOf<String>()
    private val currentDeck = mutableListOf<String>()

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
    private val smallBlind = 25
    private val bigBlind = 50

    private var autoActionJob: Job? = null
    private var lastAggressorSeat: Int = -1 // Место игрока, который ПОСЛЕДНИМ сделал Bet/Raise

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
                        is PlayerAction -> {
                            Log.d(TAG, "[$clientAddress] Сообщение распознано как PlayerAction")
                            val playerSeat = writerToSeat[writer] // Находим место игрока по его writer'у
                            if (playerSeat != null) {
                                handlePlayerAction(playerSeat, decodedMsg)
                            } else {
                                Log.w(TAG, "[$clientAddress] Получено PlayerAction, но игрок не сидит за столом (writer не найден).")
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

        return NetState(
            players = playersList,
            canStart = playersList.size >= 2,
            stage = currentStage,
            board = currentBoard.toList(),
            pot = currentPot,
            toCall = currentToCall,
            minRaise = bigBlind, // TODO: Правильно считать minRaise
            activeSeat = currentActiveSeat
        )
    }

    // ===============================================
    // --- ИСПРАВЛЕНИЕ: startHand (Шаг 7) ---
    // ===============================================
    @Synchronized
    fun startHand(): Boolean {
        Log.i(TAG, "Вызов startHand()...")
        newHandInternal() // Тасует колоду, сбрасывает все

        val players = seatPlayers.values.toList().filter { it.stack > 0 }.sortedBy { it.seat }
        if (players.size < 2) {
            Log.w(TAG, "Нельзя начать раздачу, игроков < 2")
            return false
        }

        Log.d(TAG, "Начинаем раздачу для ${players.size} игроков.")
        currentStage = "PREFLOP"

        // TODO: Правильно сдвинуть дилера
        dealerSeat = 0 // Пока дилер всегда на 0 месте

        // --- Упрощенная логика блайндов и позиций ---
        // (Нужно будет заменить на логику с dealerSeat)
        val sbPlayer = players[0]
        val bbPlayer = players[1]
        val utgPlayer = if (players.size > 2) players[2] else null

        seatPlayers[sbPlayer.seat] = sbPlayer.copy(
            stack = sbPlayer.stack - smallBlind,
            bet = smallBlind
        )
        seatPlayers[bbPlayer.seat] = bbPlayer.copy(
            stack = bbPlayer.stack - bigBlind,
            bet = bigBlind
        )

        currentPot = smallBlind + bigBlind
        currentToCall = bigBlind

        // --- Устанавливаем, кто ходит и кто "закрывает" раунд ---
        currentActiveSeat = utgPlayer?.seat ?: sbPlayer.seat // Ходит UTG или SB (если хедз-ап)
        lastAggressorSeat = bbPlayer.seat // Последний агрессор - BB
        defaultRoundClosingPlayer = bbPlayer.seat // По умолчанию раунд закроет BB
        aggressiveActionOccurredThisRound = true // Блайнды - это агрессия
        // --- КОНЕЦ ИЗМЕНЕНИЙ ---

        val handId = UUID.randomUUID().toString()

        scope.launch {
            approved.forEach { (seat, writer) ->
                val player = seatPlayers[seat]
                // Раздаем карты только тем, кто участвует (имеет стек > 0)
                if (player != null && players.any { p -> p.seat == seat }) {
                    val realCards = listOf(drawCard(), drawCard())
                    seatPlayers[seat] = player.copy(cards = realCards, folded = false, bet = player.bet) // Сохраняем bet блайндов
                    val msg = NetModels.encode(HoleCards(handId, realCards))
                    sendMessage(writer, msg)
                } else if (player != null) {
                    // Если у игрока 0 стек, просто обнуляем его карты
                    seatPlayers[seat] = player.copy(cards = emptyList(), folded = true, bet = 0)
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


        // 2. Обрабатываем действие
        var playerMadeAggressiveAction = false
        when (action.actionType) {
            "fold" -> {
                seatPlayers[seat] = player.copy(folded = true)
                Log.i(TAG, "Игрок $seat: FOLD")
            }
            "call", "check" -> { // Check - это Call(0)
                // TODO: Добавить реальную логику Call (вычет стека, добавление к bet)
                val amountToCall = currentToCall - player.bet
                val finalBet = player.bet + amountToCall // Должно быть равно currentToCall
                seatPlayers[seat] = player.copy(bet = finalBet /*, stack = player.stack - amountToCall */)
                Log.i(TAG, "Игрок $seat: ${action.actionType.uppercase()} ($amountToCall) -> Bet=$finalBet (ToCall=$currentToCall)")
            }
            "raise" -> {
                // TODO: Добавить реальную логику Raise (проверка minRaise, вычет стека, обновление currentToCall)
                val raiseAmount = action.amount // Полная сумма ставки (не добавка!)
                seatPlayers[seat] = player.copy(bet = raiseAmount /*, stack = player.stack - (raiseAmount - player.bet) */)

                // --- ВАЖНО: Обновляем агрессора и флаг ---
                lastAggressorSeat = seat
                aggressiveActionOccurredThisRound = true
                currentToCall = raiseAmount // Новая сумма для колла
                Log.i(TAG, "Игрок $seat: RAISE до $raiseAmount")
                playerMadeAggressiveAction = true
            }
            "noop" -> { // Ничего не делаем, нужно для отладки или пропуска хода
                Log.d(TAG, "Игрок $seat: NOOP")
            }
        }

        // 3. --- ПРОВЕРКА: ОСТАЛСЯ ЛИ ТОЛЬКО ОДИН ИГРОК? ---
        val activePlayers = seatPlayers.values.toList()
            .filter { !it.folded && it.stack > 0 } // Не "пас" и есть фишки
            .sortedBy { it.seat }

        Log.d(TAG, "Активных игроков осталось: ${activePlayers.size}")

        if (activePlayers.size == 1) {
            Log.i(TAG, "Остался только один игрок (Место ${activePlayers[0].seat}). Раздача завершена.")
            endHandAndAwardPot(activePlayers[0].seat)
            broadcastTableState()
            return
        }

        // 4. --- ПРОВЕРКА ОКОНЧАНИЯ РАУНДА ТОРГОВ (если игроков > 1) ---
        var roundOver = false

        // Определяем, кто должен ходить следующим
        val nextPotentialSeat = findNextPlayerToAct(seat, activePlayers)

        // Условие 1: Действие вернулось к последнему агрессору, и он НЕ сделал рейз.
        if (seat == lastAggressorSeat && !playerMadeAggressiveAction) {
            Log.d(TAG, "Условие 1: Ход вернулся к агрессору ($seat) и он не повысил.")
            roundOver = true
        }

        // Условие 2: Рейза в этом раунде НЕ БЫЛО, и действие вернулось к игроку,
        // который должен был ходить последним по умолчанию (BB или Button).
        if (!aggressiveActionOccurredThisRound && seat == defaultRoundClosingPlayer) {
            Log.d(TAG, "Условие 2: Агрессии не было, ход вернулся к закрывающему ($seat).")
            roundOver = true
        }

        // Условие 3 (Префлоп): Если BB чекает (никто не рейзил до него).
        if (currentStage == "PREFLOP" && seat == defaultRoundClosingPlayer && action.actionType == "check" && !aggressiveActionOccurredThisRound) {
            Log.d(TAG, "Условие 3 (Префлоп): BB чекнул.")
            roundOver = true
        }


        if (roundOver) {
            endBettingRound() // Вызываем функцию завершения РАУНДА ТОРГОВ
        } else {
            // Раунд не окончен, передаем ход
            currentActiveSeat = nextPotentialSeat
            Log.i(TAG, "Ход переходит к месту $currentActiveSeat")
            // Запускаем таймер для следующего игрока
            startAutoActionTimer(currentActiveSeat)
        }

        // 5. Отправляем всем новое состояние
        broadcastTableState()
    }

    // =================== КОНЕЦ ИСПРАВЛЕНИЯ ===================


    @Synchronized
    private fun endHandAndAwardPot(winnerSeat: Int) {
        Log.i(TAG, "--- РАЗДАЧА ЗАВЕРШЕНА ---")
        autoActionJob?.cancel() // Отменяем любой таймер

        val winner = seatPlayers[winnerSeat]
        if (winner != null) {
            // TODO: Реально добавить 'currentPot' и все ставки ('bet') к стеку победителя
            val totalPot = currentPot + seatPlayers.values.sumOf { it.bet }
            Log.i(TAG, "Победитель: ${winner.name} (Место $winnerSeat). Забирает банк: $totalPot")
            // seatPlayers[winnerSeat] = winner.copy(stack = winner.stack + totalPot, bet = 0)
        } else {
            Log.e(TAG, "Не найден победитель с местом $winnerSeat!")
        }

        // Сбрасываем состояние для следующей раздачи
        currentStage = "WAITING" // Готовы к новой раздаче
        currentPot = 0
        currentToCall = 0
        currentActiveSeat = -1
        lastAggressorSeat = -1
        defaultRoundClosingPlayer = -1
        aggressiveActionOccurredThisRound = false
        currentBoard.clear()

        // Сбросим ставки и карты у всех игроков (на всякий случай)
        seatPlayers.forEach { (seat, player) ->
            seatPlayers[seat] = player.copy(cards = emptyList(), folded = false, bet = 0)
        }

        // broadcastTableState() будет вызван после return из handlePlayerAction
    }

    private fun findNextPlayerToAct(currentSeat: Int, activePlayers: List<NetPlayer>): Int {
        if (activePlayers.isEmpty()) return -1 // На всякий случай

        // Ищем индекс текущего игрока в списке АКТИВНЫХ
        val currentIndex = activePlayers.indexOfFirst { it.seat == currentSeat }

        return if (currentIndex != -1) {
            // Берем следующего по кругу в списке АКТИВНЫХ
            activePlayers[(currentIndex + 1) % activePlayers.size].seat
        } else {
            // Если текущий игрок не найден (например, только что сфолдил),
            // найдем первого активного ПОСЛЕ него по номеру места
            activePlayers.firstOrNull { it.seat > currentSeat }?.seat
                ?: activePlayers.first().seat // Или самого первого, если круг замкнулся
        }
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

        Log.d(TAG, "Ожидание действия от дилера...")

        // Сбросим 'bet' у игроков только ПОСЛЕ того, как отправим состояние дилеру
        // чтобы дилер успел увидеть финальные ставки раунда
        scope.launch {
            delay(150) // Небольшая задержка
            seatPlayers.forEach { (seat, player) ->
                seatPlayers[seat] = player.copy(bet = 0)
            }
            Log.d(TAG,"Ставки ('bet') игроков обнулены для следующего раунда.")
            // broadcastTableState() // Отправим еще раз, чтобы показать обнуленные ставки? (Опционально)
        }
    }

    private fun findFirstPlayerToAct(activePlayers: List<NetPlayer>): Int {
        // TODO: Реализовать реальную логику (найти SB или первого слева от дилера)
        // А пока просто берем первого активного игрока
        return activePlayers.firstOrNull()?.seat ?: -1
    }

    private fun findLastPlayerToAct(activePlayers: List<NetPlayer>): Int {
        // TODO: Реализовать реальную логику (найти Дилера/Button)
        // А пока просто берем последнего активного игрока
        return activePlayers.lastOrNull()?.seat ?: -1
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

        currentToCall = 0
        aggressiveActionOccurredThisRound = false // <-- СБРОС ФЛАГА
        val activePlayers = seatPlayers.values.toList()
            .filter { !it.folded && it.stack > 0 }
            .sortedBy { it.seat }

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

        currentToCall = 0
        aggressiveActionOccurredThisRound = false // <-- СБРОС ФЛАГА
        val activePlayers = seatPlayers.values.toList()
            .filter { !it.folded && it.stack > 0 }
            .sortedBy { it.seat }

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

        currentToCall = 0
        aggressiveActionOccurredThisRound = false // <-- СБРОС ФЛАГА
        val activePlayers = seatPlayers.values.toList()
            .filter { !it.folded && it.stack > 0 }
            .sortedBy { it.seat }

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

        currentToCall = 0
        aggressiveActionOccurredThisRound = false
        val activePlayers = seatPlayers.values.toList()
            .filter { !it.folded && it.stack > 0 }
            .sortedBy { it.seat }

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

        currentToCall = 0
        aggressiveActionOccurredThisRound = false
        val activePlayers = seatPlayers.values.toList()
            .filter { !it.folded && it.stack > 0 }
            .sortedBy { it.seat }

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

        currentToCall = 0
        aggressiveActionOccurredThisRound = false
        val activePlayers = seatPlayers.values.toList()
            .filter { !it.folded && it.stack > 0 }
            .sortedBy { it.seat }

        currentActiveSeat = findFirstPlayerToAct(activePlayers)
    /**
     * Progressive board card dealing - добавляет карты на доску incremental (1-3 за раз)
     * Автоматически меняет stage когда достигнут threshold (Flop=3, Turn=4, River=5)
     */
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
                broadcastTableState()  // Показываем карты, но stage не меняем
            }
        } else {
            broadcastTableState()
        }
    }
     */
    private fun applyStageTransition(targetStage: String) {
        currentStage = targetStage
        pendingStageTransition = null
        
        Log.i(TAG, "✅ Stage transition: $targetStage")
        
        currentToCall = 0
        aggressiveActionOccurredThisRound = false
        
        val activePlayers = seatPlayers.values.toList()
            .filter { !it.folded && it.stack > 0 }
            .sortedBy { it.seat }
        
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
                    currentStage = "RIVER"
                    startBettingRound()
                }
            }
        } else if (shouldTransition) {
            Log.w(TAG, "⚠️ Карты отсканированы (${currentBoard.size}), но betting round еще активен (seat $currentActiveSeat). Ожидание окончания раунда...")
        }
        
        broadcastTableState()
    }
    
    /**
     * Начало нового раунда торгов (после флопа/терна/ривера)
     */
    private fun startBettingRound() {
        currentToCall = 0
        aggressiveActionOccurredThisRound = false
        
        val activePlayers = seatPlayers.values.toList()
            .filter { !it.folded && it.stack > 0 }
            .sortedBy { it.seat }
        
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

    private fun newHandInternal() {
        currentStage = "WAITING"
        currentPot = 0
        currentToCall = 0
        currentActiveSeat = -1
        lastAggressorSeat = -1
        defaultRoundClosingPlayer = -1
        aggressiveActionOccurredThisRound = false
        currentBoard.clear() // Очищаем доску
        currentDeck.clear() // Очищаем старую колоду
        currentDeck.addAll(createShuffledDeck()) // Создаем и тасуем новую

        seatPlayers.forEach { (seat, player) ->
            seatPlayers[seat] = player.copy(cards = emptyList(), folded = false, bet = 0)
        }
    }

    // --- approve/decline (без изменений) ---
    @Synchronized
    fun approveRequest(req: JoinRequest) {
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
        Log.i(TAG, "Игрок '${req.name}' одобрен. Садится на место $seat.")
        val newPlayer = NetPlayer(seat, req.name, req.stack)
        approved[seat] = writer
        writerToSeat[writer] = seat
        seatPlayers[seat] = newPlayer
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

    private suspend fun sendMessage(w: BufferedWriter, msg: String): Boolean = try { w.write(msg); w.write("\n"); w.flush(); true } catch (_: Exception) { false }
    private fun broadcastMessage(msg: String, exclude: BufferedWriter? = null) = scope.launch { approved.values.forEach { if (it != exclude) sendMessage(it, msg) } }
    override fun close() { runCatching { server?.close() }; job?.cancel() }
}