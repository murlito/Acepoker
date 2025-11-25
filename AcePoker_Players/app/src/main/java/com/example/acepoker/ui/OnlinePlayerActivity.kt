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
import com.google.gson.Gson
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class OnlinePlayerActivity : AppCompatActivity(), PokerClient.Callbacks {

    private lateinit var playerName: String
    private lateinit var tvStatus: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var btnRetry: Button
    private val TAG = "OnlinePlayerActivity"
    
    // Таймер для показа retry кнопки если approval не пришёл
    private val retryHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var retryRunnable: Runnable? = null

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
            cancelRetryTimer()  // Отменяем старый таймер
            startSearch()
        }

        // --- Запускаем первый поиск ---
        startSearch()
    }

    private fun startSearch() {
        lifecycleScope.launch {
            setStatus("Searching for dealer...")
            Log.d(TAG, "Начинаем поиск дилера (таймаут увеличен до 20 сек)...")
            
            // АВТОМАТИЧЕСКИЙ RETRY: 2 попытки по 20 секунд каждая
            var dealerInfo: Pair<String, Int>? = null
            var attemptCount = 0
            val maxAttempts = 2
            
            while (dealerInfo == null && attemptCount < maxAttempts) {
                attemptCount++
                Log.d(TAG, "🔄 Попытка $attemptCount из $maxAttempts...")
                
                if (attemptCount > 1) {
                    setStatus("Retrying... (attempt $attemptCount)")
                }
                
                // Увеличен таймаут до 20 секунд (было 8)
                dealerInfo = DiscoveryListener.listen(timeoutMs = 20000L)
                
                if (dealerInfo == null && attemptCount < maxAttempts) {
                    Log.d(TAG, "⚠️ Попытка $attemptCount не удалась, пробуем снова...")
                }
            }

            if (dealerInfo != null) {
                val host = dealerInfo.first
                val port = dealerInfo.second
                Log.d(TAG, "✅ Дилер найден после $attemptCount попыток: $host:$port")
                doConnect(host, port)
            } else {
                // Если дилер не найден после всех попыток, показываем ошибку и кнопку Retry
                Log.e(TAG, "❌ Дилер не найден после $maxAttempts попыток")
                onConnectionFailed("Dealer not found after $attemptCount attempts. Please check WiFi and try again.")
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
            cancelRetryTimer()  // Отменяем таймер
            progressBar.visibility = View.GONE
            btnRetry.visibility = View.VISIBLE
            setStatus(message)
        }
    }
    
    // Запустить таймер для показа retry кнопки
    private fun startRetryTimer() {
        cancelRetryTimer()  // Отменяем старый таймер если есть
        
        retryRunnable = Runnable {
            if (!isFinishing) {
                Log.d(TAG, "⏰ Таймаут ожидания approval (15 сек) - показываем кнопку retry")
                btnRetry.visibility = View.VISIBLE
                progressBar.visibility = View.GONE
                setStatus("Still waiting for dealer... (You can retry if needed)")
            }
        }
        retryHandler.postDelayed(retryRunnable!!, 15000) // 15 секунд
        Log.d(TAG, "⏱️ Запущен таймер retry (15 сек)")
    }
    
    // Отменить таймер
    private fun cancelRetryTimer() {
        retryRunnable?.let {
            retryHandler.removeCallbacks(it)
            retryRunnable = null
            Log.d(TAG, "⏱️ Таймер retry отменён")
        }
    }

    override fun onJoinApproved(seat: Int, state: NetState) {
        runOnUiThread {
            Log.d(TAG, "!!! ПОЛУЧЕН ОТВЕТ 'onJoinApproved' !!! Место: $seat. Переходим на стол...")
            cancelRetryTimer()  // Отменяем таймер - approval получен!
            setStatus("Approved! Joining table...")
            navigateToTable(seat, state)
        }
    }

    private fun navigateToTable(seat: Int, initialState: NetState) {
        Log.d(TAG, "Создаем Intent для перехода на MainActivity.")
        val stateJson = Gson().toJson(initialState)
        val i = Intent(this, MainActivity::class.java).apply {
            putExtra("PLAYER_NAME", playerName)
            putExtra("MY_SEAT", seat)
            putExtra("INITIAL_STATE", stateJson)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(i)
        finish()
    }

    private fun setStatus(message: String) {
        tvStatus.text = message
    }

    override fun onConnected() {
        runOnUiThread {
            Log.d(TAG, "onConnected: Соединение установлено. Отправлен запрос. Ждем одобрения дилера...")
            setStatus("Waiting for dealer approval...")
            startRetryTimer()  // Запускаем таймер - если через 15 сек approval не придёт, покажем retry
        }
    }

    override fun onJoinDeclined(reason: String) {
        onConnectionFailed("Join declined: $reason")
    }

    override fun onDisconnected() {
        if (!isFinishing) {
            onConnectionFailed("Disconnected from server.")
        }
    }

    override fun onError(t: Throwable) {
        onConnectionFailed("Connection Error: ${t.message}")
    }
    
    override fun onDestroy() {
        super.onDestroy()
        cancelRetryTimer()  // Очистка при уничтожении Activity
    }
}
