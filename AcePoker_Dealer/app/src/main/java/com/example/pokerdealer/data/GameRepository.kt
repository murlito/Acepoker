package com.example.pokerdealer.data

import com.example.pokerdealer.sync.JoinRequest // CORRECTED import
import kotlinx.coroutines.flow.Flow

interface GameRepository {
    suspend fun createGame(): Game
    fun currentGame(): Flow<Game>
    fun pendingRequests(): Flow<List<JoinRequest>> // CORRECTED from PlayerJoinRequest
    suspend fun approveRequest(id: String)
    suspend fun rejectRequest(id: String)
}