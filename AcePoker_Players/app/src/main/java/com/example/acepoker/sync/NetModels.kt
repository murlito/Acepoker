package com.example.acepoker.sync

// --- Модели для общения ---

data class NetPlayer(
    val seat: Int,
    val name: String,
    val stack: Int,
    val cards: List<String> = emptyList(),

    // --- ДОБАВЛЕНО: Статус игрока ---
    val folded: Boolean = false, // Сбросил ли карты
    val bet: Int = 0 // Сколько поставил на этой улице
)

data class NetState(
    val players: List<NetPlayer>,
    val canStart: Boolean,
    val stage: String? = null,
    val board: List<String> = emptyList(),

    // --- ДОБАВЛЕНО: Критически важные поля для игры ---
    val pot: Int = 0,
    val toCall: Int = 0,     // Сколько нужно доплатить текущему игроку
    val minRaise: Int = 0, // Минимальная сумма для рейза
    val activeSeat: Int = -1, // Чей сейчас ход (-1 если торги_закончены)
    val smallBlind: Int = 25, // Размер малого блайнда
    val bigBlind: Int = 50,   // Размер большого блайнда
    val dealerSeat: Int = -1, // Позиция дилера (кнопка D)
    val sbSeat: Int = -1,     // Позиция малого блайнда (SB)
    val bbSeat: Int = -1      // Позиция большого блайнда (BB)
)

data class JoinRequest(val id: String, val name: String, val stack: Int)
data class JoinApproved(val seat: Int, val tableState: NetState)
data class JoinDeclined(val reason: String)

data class HandStarted(val handId: String, val dealerSeat: Int)
data class HoleCards(val handId: String, val cards: List<String>)
// --- НОВОЕ: Нужно для PokerClient ---
data class CommunityCards(val handId: String, val stage: String, val cards: List<String>)

// --- ADD STACK PROTOCOL ---
data class AddStackRequest(val amount: Int)
data class AddStackApproval(val newStack: Int)
data class AddStackDeclined(val reason: String)

// --- TIP PROTOCOL ---
data class TipRequest(val amount: Int)
data class TipApproval(val approved: Boolean, val amount: Int, val totalTips: Int = 0)
data class TipReceived(val playerName: String, val amount: Int, val totalTips: Int)
