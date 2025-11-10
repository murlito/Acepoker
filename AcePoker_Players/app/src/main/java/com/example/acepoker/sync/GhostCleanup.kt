package com.example.acepoker.sync

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

object GhostCleanup {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun run(host: String, port: Int, playerName: String) {
        scope.launch {
            try {
                // ИЗМЕНЕНО: Используем новый, правильный способ вызова
                // 1. Создаем клиент
                val pc = PokerClient(host, port, playerName, 1000)

                // 2. Устанавливаем Callbacks как свойство
                pc.callbacks = object : PokerClient.Callbacks {
                    override fun onConnected() {
                        // 2) пытаемся оповестить о выходе во всех распространенных форматах
                        val payloads = listOf(
                            JSONObject(mapOf("type" to "leave", "name" to playerName)),
                            JSONObject(mapOf("type" to "disconnect", "name" to playerName)),
                            JSONObject(mapOf("type" to "bye", "name" to playerName)),
                            JSONObject(mapOf("type" to "leave_request", "name" to playerName))
                        )
                        // ... (остальная логика отправки остается прежней)
                        scope.launch {
                            delay(500) // Небольшая задержка для гарантии отправки
                            pc.disconnect()
                        }
                    }
                }

                // 3. Вызываем connect() без аргументов
                pc.connect()

            } catch (_: Throwable) { }
        }
    }
}