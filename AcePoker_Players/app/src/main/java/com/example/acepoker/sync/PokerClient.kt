package com.example.acepoker.sync

import android.util.Log
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Socket

class PokerClient(
    private val host: String,
    private val port: Int,
    private val playerName: String,
    private val stack: Int = 1000,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    companion object { private const val TAG = "PokerClient" }

    interface Callbacks {
        fun onConnected() {}
        fun onJoinApproved(seat: Int, state: NetState) {}
        fun onJoinDeclined(reason: String) {}
        fun onTableState(state: NetState) {}
        fun onHandStarted(msg: HandStarted) {}
        fun onHoleCards(msg: HoleCards) {}
        fun onStackApproved(newStack: Int) {}
        fun onStackDeclined(reason: String) {}
        fun onTipApproved(approved: Boolean, amount: Int) {}
        fun onKicked(reason: String) {}
        fun onDisconnected() {}
        fun onError(t: Throwable) {}
    }

    private var job: Job? = null
    private var socket: Socket? = null
    private var writer: BufferedWriter? = null
    var callbacks: Callbacks? = null

    fun connect() {
        if (job != null) return
        job = scope.launch {
            try {
                socket = Socket(host, port)
                val input = BufferedReader(InputStreamReader(socket!!.getInputStream()))
                writer = BufferedWriter(OutputStreamWriter(socket!!.getOutputStream()))
                callbacks?.onConnected()

                val request = WireJson.joinRequest(playerName, stack).toString()
                writer?.write(request); writer?.write("\n"); writer?.flush()

                while (isActive) {
                    val line = input.readLine() ?: break
                    Log.d("SERVER_DATA", "Получено от сервера: $line")

                    val obj = WireJson.parse(line) ?: continue
                    when (WireJson.typeOf(obj)) {
                        "join_approved" -> {
                            val msg = WireJson.toJoinApproved(obj)
                            callbacks?.onJoinApproved(msg.seat, msg.tableState)
                        }
                        "join_declined" -> {
                            val msg = WireJson.toJoinDeclined(obj)
                            callbacks?.onJoinDeclined(msg.reason)
                        }
                        "table_state" -> {
                            val state = WireJson.toNetState(obj.optJSONObject("tableState") ?: obj)
                            callbacks?.onTableState(state)
                        }
                        "hand_started" -> {
                            val msg = WireJson.toHandStarted(obj)
                            callbacks?.onHandStarted(msg)
                        }
                        "hole_cards" -> {
                            val msg = WireJson.toHoleCards(obj)
                            callbacks?.onHoleCards(msg)
                        }
                        "add_stack_approval" -> {
                            Log.d(TAG, "📥 RAW add_stack_approval JSON: $obj")
                            val msg = WireJson.toAddStackApproval(obj)
                            Log.d(TAG, "✅ Stack approved! Parsed newStack: ${msg.newStack}")
                            if (msg.newStack <= 0) {
                                Log.e(TAG, "❌ CRITICAL: newStack is ${msg.newStack}, this will fail defensive check!")
                            }
                            callbacks?.onStackApproved(msg.newStack)
                        }
                        "add_stack_declined" -> {
                            val msg = WireJson.toAddStackDeclined(obj)
                            Log.w(TAG, "❌ Stack declined: ${msg.reason}")
                            callbacks?.onStackDeclined(msg.reason)
                        }
                        "tip_approved" -> {
                            val approved = obj.optBoolean("approved", false)
                            val amount = obj.optInt("amount", 0)
                            Log.d(TAG, "🎁 Tip response: approved=$approved, amount=$amount")
                            callbacks?.onTipApproved(approved, amount)
                        }
                        "kicked" -> {
                            val reason = obj.optString("reason", "You were removed from the table")
                            Log.w(TAG, "👢 Kicked by dealer: $reason")
                            callbacks?.onKicked(reason)
                        }
                    }
                }
            } catch (t: Throwable) {
                if (isActive) callbacks?.onError(t)
            } finally {
                socket?.close()
                writer = null
                callbacks?.onDisconnected()
                job = null
            }
        }
    }

    private fun sendJson(json: JSONObject) {
        scope.launch {
            try {
                writer?.let {
                    val msg = json.toString()
                    it.write(msg)
                    it.newLine()
                    it.flush()
                    Log.d(TAG, "Sent: $msg")
                } ?: Log.w(TAG, "Cannot send, writer is null.")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to send message: ${json.optString("type")}", e)
                disconnect()
            }
        }
    }

    fun fold() {
        Log.d(TAG, "--- INSIDE PokerClient.fold() ---")
        val json = JSONObject().put("type", "fold")
        sendJson(json)
    }

    fun sendRaw(jsonString: String) {
        Log.d(TAG, "--- SENDING RAW JSON: $jsonString ---")
        try {
            val json = JSONObject(jsonString)
            sendJson(json)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse raw JSON: $jsonString", e)
        }
    }

    fun check() {
        Log.d(TAG, "--- INSIDE PokerClient.check() ---")
        val json = JSONObject().put("type", "check")
        sendJson(json)
    }

    fun call() {
        Log.d(TAG, "--- INSIDE PokerClient.call() ---")
        val json = JSONObject().put("type", "call")
        sendJson(json)
    }

    fun raise(amount: Int) {
        Log.d(TAG, "--- INSIDE PokerClient.raise() ---")
        val json = JSONObject().put("type", "raise").put("amount", amount)
        sendJson(json)
    }

    fun leaveGame() {
        scope.launch {
            val json = JSONObject().put("type", "leave")
            sendJson(json)
        }
    }

    fun requestAddStack(amount: Int) {
        Log.d(TAG, "--- INSIDE PokerClient.requestAddStack(amount=$amount) ---")
        if (amount <= 0) {
            Log.w(TAG, "Invalid amount: $amount. Must be positive.")
            return
        }
        val json = JSONObject()
            .put("type", "add_stack_request")
            .put("amount", amount)
        sendJson(json)
    }

    /**
     * Отправляет отсканированные карты на сервер.
     * Карты передаются в формате "Ah", "Kd", "2c" и т.д.
     */
    fun sendScannedCards(cards: List<String>) {
        Log.d(TAG, "--- INSIDE PokerClient.sendScannedCards(cards=$cards) ---")
        if (cards.size < 2) {
            Log.w(TAG, "Need at least 2 cards, got ${cards.size}")
            return
        }
        val cardsArray = org.json.JSONArray(cards.take(2))
        val json = JSONObject()
            .put("type", "scanned_cards")
            .put("cards", cardsArray)
        sendJson(json)
    }

    fun disconnect() {
        try { socket?.close() } catch (_: Throwable) {}
        job?.cancel()
        writer = null
        Log.d(TAG, "Disconnect called.")
    }
}
