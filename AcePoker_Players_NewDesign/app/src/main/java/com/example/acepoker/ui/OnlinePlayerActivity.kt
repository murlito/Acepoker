package com.example.acepoker.ui

import android.animation.AnimatorInflater
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.acepoker.R
import com.example.acepoker.admin.AcePokerDeviceAdmin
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
    
    private var isLockTaskActive = false
    private var devicePolicyManager: DevicePolicyManager? = null
    private var adminComponentName: ComponentName? = null
    
    private val retryHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var retryRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        
        setContentView(R.layout.activity_online_player)
        
        setupImmersiveMode()
        setupKioskSecurity()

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

        btnRetry.setOnClickListener {
            btnRetry.visibility = View.GONE
            progressBar.visibility = View.VISIBLE
            cancelRetryTimer()
            startSearch()
        }

        startSearch()
    }
    
    override fun onResume() {
        super.onResume()
        setupImmersiveMode()
    }
    
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            setupImmersiveMode()
        }
    }
    
    private fun setupImmersiveMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let { controller ->
                controller.hide(
                    android.view.WindowInsets.Type.statusBars() 
                    or android.view.WindowInsets.Type.navigationBars()
                )
                controller.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            )
        }
    }
    
    private fun setupKioskSecurity() {
        Log.d(TAG, "🔒 Setting up Kiosk security in OnlinePlayerActivity...")
        
        devicePolicyManager = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        adminComponentName = AcePokerDeviceAdmin.getComponentName(this)
        
        val isDeviceOwner = devicePolicyManager?.isDeviceOwnerApp(packageName) ?: false
        Log.d(TAG, "   📱 Is Device Owner: $isDeviceOwner")
        
        if (isDeviceOwner) {
            setupDeviceOwnerLockTask()
        }
    }
    
    private fun setupDeviceOwnerLockTask() {
        val dpm = devicePolicyManager ?: return
        val admin = adminComponentName ?: return
        
        try {
            val packagesToWhitelist = arrayOf(
                packageName,
                "com.android.systemui"
            )
            
            dpm.setLockTaskPackages(admin, packagesToWhitelist)
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    dpm.clearUserRestriction(admin, android.os.UserManager.DISALLOW_CREATE_WINDOWS)
                } catch (e: Exception) {
                    Log.w(TAG, "⚠️ Could not clear DISALLOW_CREATE_WINDOWS")
                }
            }
            
            startLockTask()
            isLockTaskActive = true
            
            Log.d(TAG, "🔒 DEVICE OWNER KIOSK MODE ACTIVATED in OnlinePlayerActivity!")
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to setup Lock Task Mode: ${e.message}", e)
        }
    }
    
    private fun stopLockTaskIfActive() {
        if (isLockTaskActive) {
            try {
                stopLockTask()
                isLockTaskActive = false
            } catch (e: Exception) {
                Log.e(TAG, "❌ Failed to stop Lock Task: ${e.message}", e)
            }
        }
    }
    
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        Log.d(TAG, "⚠️ Back button pressed in OnlinePlayerActivity")
        showExitPasswordDialog()
    }
    
    private fun showExitPasswordDialog() {
        val builder = AlertDialog.Builder(this)
        builder.setTitle("🔒 Выход из приложения")
        builder.setMessage("Введите PIN код для выхода:")
        builder.setCancelable(true)
        
        val input = android.widget.EditText(this)
        input.inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
        input.hint = "PIN код"
        builder.setView(input)
        
        builder.setPositiveButton("ВЫЙТИ") { dialog, _ ->
            val enteredPin = input.text.toString()
            val CORRECT_PIN = "1234"
            
            if (enteredPin == CORRECT_PIN) {
                Toast.makeText(this, "✅ Выход разрешен", Toast.LENGTH_SHORT).show()
                stopLockTaskIfActive()
                finishAffinity()
            } else {
                Toast.makeText(this, "❌ Неверный PIN код!", Toast.LENGTH_SHORT).show()
            }
            dialog.dismiss()
        }
        
        builder.setNegativeButton("ОТМЕНА") { dialog, _ ->
            dialog.dismiss()
        }
        
        try {
            builder.create().show()
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to show exit dialog: ${e.message}", e)
        }
    }

    private fun startSearch() {
        lifecycleScope.launch {
            setStatus("Searching for dealer...")
            Log.d(TAG, "Начинаем поиск дилера (таймаут увеличен до 20 сек)...")
            
            var dealerInfo: Pair<String, Int>? = null
            var attemptCount = 0
            val maxAttempts = 2
            
            while (dealerInfo == null && attemptCount < maxAttempts) {
                attemptCount++
                Log.d(TAG, "🔄 Попытка $attemptCount из $maxAttempts...")
                
                if (attemptCount > 1) {
                    setStatus("Retrying... (attempt $attemptCount)")
                }
                
                // КРИТИЧНО: Передаём context для MulticastLock!
                // Без этого некоторые планшеты не получают UDP broadcast.
                dealerInfo = DiscoveryListener.listen(context = this@OnlinePlayerActivity, timeoutMs = 20000L)
                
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

    private fun onConnectionFailed(message: String) {
        runOnUiThread {
            Log.e(TAG, "Connection Failed: $message")
            cancelRetryTimer()
            progressBar.visibility = View.GONE
            btnRetry.visibility = View.VISIBLE
            setStatus(message)
        }
    }
    
    private fun startRetryTimer() {
        cancelRetryTimer()
        
        retryRunnable = Runnable {
            if (!isFinishing) {
                Log.d(TAG, "⏰ Таймаут ожидания approval (15 сек) - показываем кнопку retry")
                btnRetry.visibility = View.VISIBLE
                progressBar.visibility = View.GONE
                setStatus("Still waiting for dealer... (You can retry if needed)")
            }
        }
        retryHandler.postDelayed(retryRunnable!!, 15000)
        Log.d(TAG, "⏱️ Запущен таймер retry (15 сек)")
    }
    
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
            cancelRetryTimer()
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
            startRetryTimer()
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
        cancelRetryTimer()
    }
}
