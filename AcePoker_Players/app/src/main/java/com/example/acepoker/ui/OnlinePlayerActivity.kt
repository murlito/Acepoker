package com.example.acepoker.ui

import android.animation.AnimatorInflater
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.acepoker.R
import com.example.acepoker.sync.ConnectionHolder
import com.example.acepoker.sync.DiscoveryListener
import com.example.acepoker.sync.NetState
import com.example.acepoker.sync.PokerClient
import com.google.gson.Gson // <-- ДОБАВЛЕН ИМПОРТ
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class OnlinePlayerActivity : AppCompatActivity(), PokerClient.Callbacks {

    private lateinit var playerName: String
    private lateinit var tvStatus: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var btnRetry: Button
    private val TAG = "OnlinePlayerActivity"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_online_player)

        // --- Привязываем все View ---
        tvStatus = findViewById(R.id.tvStatus)
        progressBar = findViewById(R.id.progressBar)
        btnRetry = findViewById(R.id.btnRetry)
        val logoImageView = findViewById<ImageView>(R.id.logoImageView)

        AnimatorInflater.loadAnimator(this, R.animator.rotator_x).apply {
            setTarget(logoImageView)
            start()
        }

        val prefs = getSharedPreferences("acepoker", MODE_PRIVATE)
        playerName = intent.getStringExtra("PLAYER_NAME") ?: prefs.getString("player_name", "Player") ?: "Player"

        // --- Устанавливаем слушатель для кнопки Retry ---
        btnRetry.setOnClickListener {
            btnRetry.visibility = View.GONE
            progressBar.visibility = View.VISIBLE
            startSearch()
        }

        // --- Запускаем первый поиск ---
        startSearch()
    }

    private fun startSearch() {
        lifecycleScope.launch {
            setStatus("Searching for dealer...")
            Log.d(TAG, "Начинаем поиск дилера...")
            val dealerInfo = DiscoveryListener.listen()

            if (dealerInfo != null) {
                val host = dealerInfo.first
                val port = dealerInfo.second
                doConnect(host, port)
            } else {
                // Если дилер не найден, показываем ошибку и кнопку Retry
                onConnectionFailed("Dealer not found. Please try again.")
            }
        }
    }

    private fun doConnect(host: String, port: Int) {
        setStatus("Connecting to $host:$port...")
        Log.d(TAG, "Создаем PokerClient для игрока '$playerName'")
        val client = PokerClient(host, port, playerName)
        ConnectionHolder.attachClient(client, this)
        Log.d(TAG, "Клиент создан и слушает ответы. Ждем ответа от сервера.")
    }

    // --- Функция, которая вызывается при любой ошибке подключения ---
    private fun onConnectionFailed(message: String) {
        runOnUiThread {
            Log.e(TAG, "Connection Failed: $message")
            progressBar.visibility = View.GONE
            btnRetry.visibility = View.VISIBLE
            setStatus(message)
        }
    }

    override fun onJoinApproved(seat: Int, state: NetState) {
        runOnUiThread {
            Log.d(TAG, "!!! ПОЛУЧЕН ОТВЕТ 'onJoinApproved' !!! Место: $seat. Переходим на стол...")
            setStatus("Approved! Joining table...")
            navigateToTable(seat, state)
        }
    }

    // =================== ИСПРАВЛЕНИЕ КРЭША ЗДЕСЬ ===================
    /**
     * Эта функция исправлена.
     * Вместо создания неполного JSON вручную,
     * она использует Gson для полной и правильной сериализации.
     * Это исправит NullPointerException в MainActivity.
     */
    private fun navigateToTable(seat: Int, initialState: NetState) {
        Log.d(TAG, "Создаем Intent для перехода на MainActivity.")

        // --- ИСПРАВЛЕНИЕ: Используем Gson для полной и правильной сериализации ---
        val stateJson = Gson().toJson(initialState)
        // ----------------------------------------------------------------------

        val i = Intent(this, MainActivity::class.java).apply {
            putExtra("PLAYER_NAME", playerName)
            putExtra("MY_SEAT", seat)
            putExtra("INITIAL_STATE", stateJson) // <-- Теперь это полный JSON
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(i)
        finish()
    }
    // =================== КОНЕЦ ИСПРАВЛЕНИЯ ===================

    private fun setStatus(message: String) {
        tvStatus.text = message
    }

    override fun onConnected() {
        runOnUiThread {
            Log.d(TAG, "onConnected: Соединение установлено. Отправлен запрос. Ждем одобрения дилера...")
            setStatus("Waiting for dealer approval...")
        }
    }

    override fun onJoinDeclined(reason: String) {
        // --- Показываем ошибку и кнопку Retry ---
        onConnectionFailed("Join declined: $reason")
    }

    override fun onDisconnected() {
        if (!isFinishing) {
            // --- Показываем ошибку и кнопку Retry ---
            onConnectionFailed("Disconnected from server.")
        }
    }

    override fun onError(t: Throwable) {
        // --- Показываем ошибку и кнопку Retry ---
        onConnectionFailed("Connection Error: ${t.message}")
    }
}