package com.example.acepoker.ui

import android.content.Intent
import android.os.Bundle
import android.text.method.ScrollingMovementMethod
import android.util.Log
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.acepoker.R
import com.example.acepoker.sync.ConnectionHolder
import com.example.acepoker.sync.PokerClient
import com.example.acepoker.sync.NetState
import com.google.gson.Gson // <-- ДОБАВЛЕН ИМПОРТ
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class DebugConnectActivity : AppCompatActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private lateinit var etHost: EditText
    private lateinit var etPort: EditText
    private lateinit var etName: EditText
    private lateinit var etStack: EditText
    private lateinit var tvLog: TextView
    private lateinit var btnConnect: Button
    private lateinit var btnOpenGame: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_debug_connect)

        etHost = findViewById(R.id.etHost)
        etPort = findViewById(R.id.etPort)
        etName = findViewById(R.id.etName)
        etStack = findViewById(R.id.etStack)
        tvLog = findViewById<TextView>(R.id.tvLog).apply {
            movementMethod = ScrollingMovementMethod()
        }
        btnConnect = findViewById(R.id.btnConnect)
        btnOpenGame = findViewById(R.id.btnOpenGame)

        btnConnect.setOnClickListener { doConnect() }

        btnOpenGame.setOnClickListener {
            val playerName = etName.text.toString().ifBlank { "Player" }
            val intent = Intent(this, MainActivity::class.java).apply {
                putExtra("PLAYER_NAME", playerName)
            }
            startActivity(intent)
        }
    }

    /** Подключение клиента к дилеру */
    private fun doConnect() {
        val host = etHost.text.toString().trim()
        val port = etPort.text.toString().trim().toIntOrNull() ?: 49377
        val playerName = etName.text.toString().ifBlank { "Player" }
        val stack = etStack.text.toString().toIntOrNull() ?: 1000

        if (host.isEmpty()) {
            toast("Enter host")
            return
        }

        log("Connecting to $host:$port...")

        scope.launch {
            try {
                val client = PokerClient(host, port, playerName, stack)

                val callbacks = object : PokerClient.Callbacks {
                    override fun onConnected() {
                        runOnUiThread { log("CONNECTED → join_request auto-sent") }
                    }

                    override fun onTableState(state: NetState) {
                        runOnUiThread { log("← Received table_state with ${state.players.size} players") }
                    }

                    // --- ИСПРАВЛЕНИЕ ЗДЕСЬ ---
                    override fun onJoinApproved(seat: Int, state: NetState) {
                        runOnUiThread {
                            log("✓ JOIN APPROVED! Seat #$seat")
                            // ВЫЗЫВАЕМ ПЕРЕХОД НА СТОЛ
                            navigateToTable(seat, state)
                        }
                    }
                    // --- КОНЕЦ ИСПРАВЛЕНИЯ ---

                    override fun onJoinDeclined(reason: String) {
                        runOnUiThread { log("✗ JOIN DECLINED: $reason") }
                    }

                    override fun onDisconnected() {
                        runOnUiThread { log("DISCONNECTED") }
                    }
                }

                ConnectionHolder.attachClient(client, callbacks)
            } catch (t: Throwable) {
                runOnUiThread { log("CONNECT FAILED: ${t.message}") }
            }
        }
    }

    // --- ДОБАВЛЕНА ФУНКЦИЯ ПЕРЕХОДА (скопирована из OnlinePlayerActivity) ---
    private fun navigateToTable(seat: Int, initialState: NetState) {
        Log.d("DebugConnect", "Создаем Intent для перехода на MainActivity.")

        val stateJson = Gson().toJson(initialState)
        val playerName = etName.text.toString().ifBlank { "Player" }

        val i = Intent(this, MainActivity::class.java).apply {
            putExtra("PLAYER_NAME", playerName)
            putExtra("MY_SEAT", seat)
            putExtra("INITIAL_STATE", stateJson)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(i)
        finish() // Закрываем этот экран
    }
    // --- КОНЕЦ ДОБАВЛЕНИЯ ---

    private fun log(line: String) {
        Log.d("DebugConnect", line)
        tvLog.append(line + "\n")
        val layout = tvLog.layout ?: return
        val scrollAmount = layout.getLineTop(tvLog.lineCount) - tvLog.height
        tvLog.scrollTo(0, if (scrollAmount > 0) scrollAmount else 0)
    }

    private fun toast(s: String) =
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        super.onDestroy()
        ConnectionHolder.getClient()?.disconnect()
        scope.cancel()
    }
}