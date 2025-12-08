package com.example.pokerdealer.sync

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonParser
import java.util.UUID // <-- Убедись, что этот импорт есть

// --- Модели для общения ---

data class NetPlayer(
    val seat: Int,
    val name: String,
    val stack: Int,
    val cards: List<String> = emptyList(),
    val folded: Boolean = false,
    val bet: Int = 0,
    val allIn: Boolean = false,
    val totalPutInPot: Int = 0,
    val frontChips: Int = 0 // Фишки на столе (не сбрасываются при смене улицы)
)

data class NetState(
    val players: List<NetPlayer>,
    val canStart: Boolean,
    val stage: String? = null,
    val board: List<String> = emptyList(),
    val pot: Int = 0,
    val toCall: Int = 0,
    val minRaise: Int = 0,
    val activeSeat: Int = -1,
    val smallBlind: Int = 25,
    val bigBlind: Int = 50,
    val dealerSeat: Int = -1,
    val sbSeat: Int = -1,
    val bbSeat: Int = -1,
    val showdownInfo: List<ShowdownInfo>? = null  // Раскрытые карты при showdown
)

data class JoinRequest(val id: String, val name: String, val stack: Int)
data class JoinApproved(val seat: Int, val tableState: NetState)
data class JoinDeclined(val reason: String)

data class HandStarted(val handId: String, val dealerSeat: Int)
data class HoleCards(val handId: String, val cards: List<String>)
data class CommunityCards(val handId: String, val stage: String, val cards: List<String>)
data class PlayerAction(val actionType: String, val amount: Int = 0)

// Игрок отправляет отсканированные карты на сервер
data class ScannedCards(val cards: List<String>)

data class AddStackRequest(val id: String, val amount: Int)
data class AddStackApproval(val approved: Boolean, val newStack: Int)
data class StackUpdated(val seat: Int, val playerName: String, val newStack: Int, val addedAmount: Int, val initiator: String)

// --- TIP PROTOCOL ---
data class TipRequest(val id: String, val amount: Int)
data class TipApproval(val approved: Boolean, val amount: Int)
data class TipReceived(val playerName: String, val amount: Int, val totalTips: Int)

// --- SHOWDOWN PROTOCOL ---
// Информация о раскрытых картах и комбинации игрока при showdown
data class ShowdownInfo(
    val seat: Int,
    val playerName: String,
    val holeCards: List<String>,           // Раскрытые карты игрока (отсканированные)
    val bestFiveCards: List<String>,       // 5 лучших карт комбинации
    val combinationName: String,           // Название комбинации (Full House, Flush, etc)
    val isWinner: Boolean,                 // Победил ли игрок
    val winAmount: Int = 0                 // Сколько выиграл
)

// Broadcast при showdown
data class ShowdownUpdate(
    val showdownPlayers: List<ShowdownInfo>,
    val board: List<String>,
    val winners: List<Int>                 // Список seat'ов победителей
)

// --- Объект для декодирования/кодирования сообщений ---
object NetModels {

    private val gson = Gson()

    /**
     * "Умный" декодер. Он смотрит на поля в JSON
     * и угадывает, в какой класс его превратить.
     */
    fun decode(jsonString: String): Any? {
        return try {
            val obj = JsonParser.parseString(jsonString).asJsonObject

            // --- ИСПРАВЛЕНИЕ НАЧАЛО ---
            // Мы ищем ключ "type", так как клиент шлет {"type":"fold"}
            when {
                obj.has("type") -> {
                    val type = obj.get("type").asString

                    if (type == "join_request") {
                        // --- Это логика JoinRequest (без изменений) ---
                        val name = obj.get("name").asString
                        val stack = obj.get("stack").asInt
                        // Мы сами генерируем ID на сервере, раз клиент его не шлет
                        val newId = UUID.randomUUID().toString()
                        JoinRequest(id = newId, name = name, stack = stack)

                    } else if (type == "add_stack_request") {
                        val amount = obj.get("amount").asInt
                        val requestId = UUID.randomUUID().toString()
                        AddStackRequest(id = requestId, amount = amount)

                    } else if (type == "tip") {
                        val amount = obj.get("amount").asInt
                        val tipId = UUID.randomUUID().toString()
                        TipRequest(id = tipId, amount = amount)

                    } else if (type == "fold" || type == "call" || type == "raise" || type == "check" || type == "bet") {
                        // --- ЭТО ИСПРАВЛЕНИЕ ---
                        // Клиент прислал {"type":"fold"} или {"type":"raise", "amount":50} или {"type":"bet", "amount":100}
                        // Нам нужно создать наш класс PlayerAction, где поле называется actionType
                        val amount = if (obj.has("amount")) obj.get("amount").asInt else 0
                        PlayerAction(actionType = type, amount = amount)

                    } else if (type == "scanned_cards") {
                        // Игрок отсканировал карты и отправляет их на сервер
                        val cardsArray = obj.getAsJsonArray("cards")
                        val cards = cardsArray.map { it.asString }
                        ScannedCards(cards = cards)

                    } else {
                        // Неизвестный "type"
                        Log.w("NetModels", "Неизвестный 'type' в сообщении: $jsonString")
                        null
                    }
                }
                // --- ИСПРАВЛЕНИЕ КОНЕЦ ---

                // Клиент шлет: {"actionType":"..."}
                // (Оставляем это для обратной совместимости, если понадобится)
                obj.has("actionType") -> {
                    gson.fromJson(jsonString, PlayerAction::class.java)
                }

                else -> {
                    Log.w("NetModels", "Неизвестный тип сообщения (нет 'type' или 'actionType'): $jsonString")
                    null
                }
            }

        } catch (e: Exception) {
            Log.e("NetModels", "Ошибка декодирования JSON: $jsonString", e)
            null
        }
    }

    // --- ДОБАВЛЕНО: Функция для кодирования сообщений в JSON ---
    fun encode(message: Any): String {
        return gson.toJson(message)
    }
}
