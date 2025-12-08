package com.example.pokerdealer.sync

import com.example.pokerdealer.engine.Card
import org.json.JSONArray
import org.json.JSONObject

/**
 * Серверная версия WireJson.
 * Отвечает за *создание* JSON-сообщений для отправки клиентам.
 */
object WireJson {
    fun parse(line: String?): JSONObject? = try { JSONObject(line) } catch (_: Throwable) { null }
    fun typeOf(json: JSONObject?): String = json?.optString("type") ?: ""

    // --- СООБЩЕНИЯ ОТ СЕРВЕРА К КЛИЕНТУ ---

    fun joinApproved(seat: Int, state: NetState): String {
        val json = JSONObject()
            .put("type", "join_approved")
            .put("seat", seat)
            // Используем исправленную функцию fromNetState
            .put("tableState", fromNetState(state))
        return json.toString()
    }

    fun joinDeclined(reason: String): String {
        val json = JSONObject()
            .put("type", "join_declined")
            .put("reason", reason)
        return json.toString()
    }

    fun handStarted(handId: String, dealerSeat: Int): String {
        val json = JSONObject()
            .put("type", "hand_started")
            .put("handId", handId)
            .put("dealerSeat", dealerSeat)
        return json.toString()
    }

    fun holeCards(handId: String, cards: List<Card>): String {
        val json = JSONObject()
            .put("type", "hole_cards")
            .put("handId", handId)
            .put("cards", JSONArray(cards.map { it.toString() }))
        return json.toString()
    }

    fun tableState(state: NetState): String {
        val json = JSONObject()
            .put("type", "table_state")
            // Используем исправленную функцию fromNetState
            .put("tableState", fromNetState(state))
        return json.toString()
    }

    fun addStackApproval(approved: Boolean, newStack: Int): String {
        val json = JSONObject()
            .put("type", "add_stack_approval")
            .put("approved", approved)
            .put("newStack", newStack)
        return json.toString()
    }

    fun stackUpdated(seat: Int, playerName: String, newStack: Int, addedAmount: Int, initiator: String): String {
        val json = JSONObject()
            .put("type", "stack_updated")
            .put("seat", seat)
            .put("playerName", playerName)
            .put("newStack", newStack)
            .put("addedAmount", addedAmount)
            .put("initiator", initiator)
        return json.toString()
    }

    // --- УДАЛЕНА НЕНУЖНАЯ ФУНКЦИЯ ---
    // fun communityCards(...)


    // =================== ИСПРАВЛЕНИЕ ЗДЕСЬ ===================
    /**
     * Превращает объект NetState в JSONObject.
     * Эта версия ИСПРАВЛЕНА и добавляет все недостающие поля.
     */
    private fun fromNetState(state: NetState): JSONObject {
        val json = JSONObject()

        // 1. Конвертируем список игроков
        val playersArray = JSONArray()
        state.players.forEach { player ->
            playersArray.put(JSONObject()
                .put("seat", player.seat)
                .put("name", player.name)
                .put("stack", player.stack)
                .put("folded", player.folded)
                .put("bet", player.bet)
                .put("frontChips", player.frontChips) // Фишки на столе (не сбрасываются при смене улицы)
                // Карты игрока (cards) не отправляются в общем состоянии
            )
        }
        json.put("players", playersArray)

        // 2. Конвертируем карты на столе
        json.put("board", JSONArray(state.board.map { it.toString() }))

        // 3. Добавляем остальные поля
        json.put("canStart", state.canStart)
        json.put("stage", state.stage)

        // --- ВОТ ИСПРАВЛЕНИЕ (ЭТИ СТРОКИ БЫЛИ НУЖНЫ) ---
        json.put("pot", state.pot)
        json.put("toCall", state.toCall)
        json.put("minRaise", state.minRaise)
        json.put("activeSeat", state.activeSeat) // <-- САМОЕ ВАЖНОЕ
        json.put("smallBlind", state.smallBlind)
        json.put("bigBlind", state.bigBlind)
        json.put("dealerSeat", state.dealerSeat)
        json.put("sbSeat", state.sbSeat)
        json.put("bbSeat", state.bbSeat)
        // ---------------------------------------------
        
        // Showdown info - раскрытые карты и комбинации (always include to distinguish null vs empty)
        val showdownArray = JSONArray()
        state.showdownInfo?.forEach { info ->
            showdownArray.put(JSONObject()
                .put("seat", info.seat)
                .put("playerName", info.playerName)
                .put("holeCards", JSONArray(info.holeCards))
                .put("bestFiveCards", JSONArray(info.bestFiveCards))
                .put("combinationName", info.combinationName)
                .put("isWinner", info.isWinner)
                .put("winAmount", info.winAmount)
            )
        }
        json.put("showdownInfo", showdownArray)

        return json
    }
    // =================== КОНЕЦ ИСПРАВЛЕНИЯ ===================
}
