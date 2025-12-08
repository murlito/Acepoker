package com.example.acepoker.sync

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

object WireJson {

    fun parse(line: String?): JSONObject? = try { JSONObject(line) } catch (_: Throwable) { null }

    // =================== ГЛАВНОЕ ИСПРАВЛЕНИЕ ЗДЕСЬ ===================
    //
    //    Дилер (Сервер) шлет JSON без поля "type".
    //    Эта функция "угадывает" тип сообщения по его содержимому.
    //
    fun typeOf(json: JSONObject?): String {
        if (json == null) return ""

        // Сначала пробуем "классический" способ (для сообщений от клиента)
        val type = json.optString("type")
        if (type.isNotBlank()) return type

        // --- Если "type" нет, угадываем по полям (для сообщений от сервера) ---

        // Сообщение: {"seat":..., "tableState":{...}}
        if (json.has("seat") && json.has("tableState")) {
            return "join_approved" // <-- Мы "придумываем" этот тип
        }

        // Сообщение: {"reason":"..."}
        if (json.has("reason")) {
            return "join_declined"
        }

        // Сообщение: {"handId":..., "cards":[...]}
        if (json.has("handId") && json.has("cards")) {
            return "hole_cards"
        }

        // Сообщение: {"handId":..., "dealerSeat":...}
        if (json.has("handId") && json.has("dealerSeat")) {
            return "hand_started"
        }

        // Сообщение: {"players":[...], "activeSeat":...}
        // (Это сообщение NetState, которое приходит само по себе)
        if (json.has("players") && json.has("activeSeat")) {
            return "table_state"
        }

        Log.w("WireJson", "Не удалось определить тип сообщения: $json")
        return ""
    }
    // =================== КОНЕЦ ИСПРАВЛЕНИЯ ===================


    // ---- СООБЩЕНИЯ ОТ КЛИЕНТА К СЕРВЕРУ ----

    fun joinRequest(name: String, stack: Int): JSONObject =
        JSONObject().put("type", "join_request")
            .put("name", name)
            .put("stack", stack)

    // ---- ЛОГИКА ЧТЕНИЯ СООБЩЕКНИЙ ОТ СЕРВERA ----

    fun toJoinApproved(json: JSONObject): JoinApproved {
        val seat = json.optInt("seat", -1)
        val state = toNetState(json.optJSONObject("tableState") ?: JSONObject())
        return JoinApproved(seat, state)
    }

    fun toJoinDeclined(json: JSONObject): JoinDeclined =
        JoinDeclined(json.optString("reason", "Declined"))


    fun toNetState(json: JSONObject): NetState {
        // Парсим игроков
        val playersJson = json.optJSONArray("players") ?: JSONArray()
        val list = buildList {
            for (i in 0 until playersJson.length()) {
                val p = playersJson.optJSONObject(i) ?: continue

                val cardsJson = p.optJSONArray("cards")
                val cardsList = mutableListOf<String>()
                if (cardsJson != null) {
                    for (j in 0 until cardsJson.length()) {
                        cardsList.add(cardsJson.getString(j))
                    }
                }

                add(
                    NetPlayer(
                        seat = p.optInt("seat", -1),
                        name = p.optString("name", ""),
                        stack = p.optInt("stack", 0),
                        cards = cardsList,
                        folded = p.optBoolean("folded", false),
                        bet = p.optInt("bet", 0),
                        frontChips = p.optInt("frontChips", 0)
                    )
                )
            }
        }
        val canStart = json.optBoolean("canStart", false)
        val stage = json.optString("stage", null)

        // Парсим карты стола
        val boardJson = json.optJSONArray("board")
        val boardList = mutableListOf<String>()
        if (boardJson != null) {
            for (i in 0 until boardJson.length()) {
                boardList.add(boardJson.getString(i))
            }
        }

        val pot = json.optInt("pot", 0)
        val toCall = json.optInt("toCall", 0)
        val minRaise = json.optInt("minRaise", 0)
        val activeSeat = json.optInt("activeSeat", -1)
        val smallBlind = json.optInt("smallBlind", 25)
        val bigBlind = json.optInt("bigBlind", 50)
        val dealerSeat = json.optInt("dealerSeat", -1)
        val sbSeat = json.optInt("sbSeat", -1)
        val bbSeat = json.optInt("bbSeat", -1)
        
        // Парсим showdownInfo
        val showdownJson = json.optJSONArray("showdownInfo")
        val showdownInfoList: List<ShowdownInfo>? = if (showdownJson != null && showdownJson.length() > 0) {
            buildList {
                for (i in 0 until showdownJson.length()) {
                    val s = showdownJson.optJSONObject(i) ?: continue
                    
                    val holeCardsJson = s.optJSONArray("holeCards")
                    val holeCards = mutableListOf<String>()
                    if (holeCardsJson != null) {
                        for (j in 0 until holeCardsJson.length()) {
                            holeCards.add(holeCardsJson.getString(j))
                        }
                    }
                    
                    val bestFiveJson = s.optJSONArray("bestFiveCards")
                    val bestFiveCards = mutableListOf<String>()
                    if (bestFiveJson != null) {
                        for (j in 0 until bestFiveJson.length()) {
                            bestFiveCards.add(bestFiveJson.getString(j))
                        }
                    }
                    
                    add(ShowdownInfo(
                        seat = s.optInt("seat", -1),
                        playerName = s.optString("playerName", ""),
                        holeCards = holeCards,
                        bestFiveCards = bestFiveCards,
                        combinationName = s.optString("combinationName", ""),
                        isWinner = s.optBoolean("isWinner", false),
                        winAmount = s.optInt("winAmount", 0)
                    ))
                }
            }
        } else null

        return NetState(
            players = list,
            canStart = canStart,
            stage = stage,
            board = boardList,
            pot = pot,
            toCall = toCall,
            minRaise = minRaise,
            activeSeat = activeSeat,
            smallBlind = smallBlind,
            bigBlind = bigBlind,
            dealerSeat = dealerSeat,
            sbSeat = sbSeat,
            bbSeat = bbSeat,
            showdownInfo = showdownInfoList
        )
    }


    fun toHandStarted(json: JSONObject): HandStarted =
        HandStarted(json.optString("handId", ""), json.optInt("dealerSeat", 0))

    fun toHoleCards(json: JSONObject): HoleCards {
        val arr = json.optJSONArray("cards") ?: JSONArray()
        return HoleCards(json.optString("handId", ""), List(arr.length()) { arr.getString(it) })
    }

    fun toAddStackApproval(json: JSONObject): AddStackApproval {
        val newStack = json.optInt("newStack", 0)
        Log.d("WireJson", "🔍 Parsing add_stack_approval: has 'newStack'=${json.has("newStack")}, value=$newStack, approved=${json.optBoolean("approved", false)}")
        return AddStackApproval(newStack)
    }

    fun toAddStackDeclined(json: JSONObject): AddStackDeclined {
        val reason = json.optString("reason", "Request declined")
        return AddStackDeclined(reason)
    }
}
