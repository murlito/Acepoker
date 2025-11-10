package com.example.pokerdealer.data

import com.example.pokerdealer.engine.Card
import com.example.pokerdealer.data.Player

// Определяет состояние одной игры
data class Game(
    val id: String,
    val players: List<Player> = emptyList(),
    val board: List<Card> = emptyList(),
    val pot: Int = 0
)