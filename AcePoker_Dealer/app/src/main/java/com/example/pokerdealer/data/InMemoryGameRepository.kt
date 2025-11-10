package com.example.pokerdealer.data

import com.example.pokerdealer.sync.JoinRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull

class InMemoryGameRepository : GameRepository {

    // Хранит текущую игру, может быть null, если игры нет
    private val _game = MutableStateFlow<Game?>(null)

    // Хранит список запросов на присоединение
    private val _requests = MutableStateFlow<List<JoinRequest>>(emptyList())

    override suspend fun createGame(): Game {
        val code = generateTableId()
        // ИСПРАВЛЕНО: Используем правильный параметр 'id' вместо 'tableCode'
        val game = Game(id = code)
        _game.value = game

        // Теперь при создании игры список запросов будет изначально пустым
        _requests.value = emptyList()

        return game
    }

    // ИСПРАВЛЕНО: Функция теперь правильно обрабатывает null и возвращает Flow<Game>
    override fun currentGame(): Flow<Game> = _game.asStateFlow().filterNotNull()

    // ИСПРАВЛЕНО: Используем правильный класс JoinRequest
    override fun pendingRequests(): Flow<List<JoinRequest>> = _requests.asStateFlow()

    // Временная функция-заглушка для генерации ID
    private fun generateTableId(): String {
        return (1000..9999).random().toString()
    }

    // Эти функции нужно будет реализовать позже
    override suspend fun approveRequest(id: String) {
        // TODO: Реализовать логику одобрения запроса
    }

    override suspend fun rejectRequest(id: String) {
        // TODO: Реализовать логику отклонения запроса
    }
}