package com.example.pokerdealer.data

import com.example.pokerdealer.engine.Card
import com.example.pokerdealer.sync.NetPlayer
import java.lang.Integer.min

data class Player(
    val seat: Int,
    val name: String,
    var stack: Int,

    // --- ДОБАВЛЕНО: Эти поля нужны для GameEngine ---
    var folded: Boolean = false,
    var bet: Int = 0 // Общая ставка в этом раунде
    // ------------------------------------------
) {
    companion object {
        fun fromNetPlayer(netPlayer: NetPlayer): Player {
            return Player(
                seat = netPlayer.seat,
                name = netPlayer.name,
                stack = netPlayer.stack,
                folded = netPlayer.folded,
                bet = netPlayer.bet
            )
        }
    }

    /**
     * Ставит 'amount' в банк.
     * Возвращает фактически поставленную сумму.
     */
    fun postBet(amount: Int): Int {
        val toPay = min(amount, stack)
        stack -= toPay
        bet += toPay
        return toPay
    }
}