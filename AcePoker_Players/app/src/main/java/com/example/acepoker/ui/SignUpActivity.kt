package com.example.acepoker.ui

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.acepoker.R
import android.content.Intent
import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import com.example.acepoker.admin.KioskAdminReceiver

class SignUpActivity : AppCompatActivity() {

    private lateinit var etName: EditText
    private lateinit var btnRegister: Button
    private lateinit var secretExitZone: View
    
    // Secret exit zone tap tracking
    private var tapCount = 0
    private var lastTapTime = 0L
    private val TAP_TIMEOUT = 3000L // 3 seconds
    private val REQUIRED_TAPS = 5
    
    companion object {
        private const val DEBUG_TAG = "POKER_DEBUG"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_up)
        
        // Получаем SharedPreferences ОДИН РАЗ для всего метода
        val settingsPrefs = getSharedPreferences("acepoker_settings", MODE_PRIVATE)
        val prefs = getSharedPreferences("acepoker", MODE_PRIVATE)
        
        // ===== KIOSK MODE INITIALIZATION =====
        // ВАЖНО! Не включаем KIOSK режим пока не получено USB разрешение
        val usbPermissionObtained = settingsPrefs.getBoolean("usb_permission_obtained", false)
        
        if (usbPermissionObtained) {
            Log.d(DEBUG_TAG, "✅ USB разрешение получено ранее - включаем KIOSK режим")
            setupKioskMode()
        } else {
            Log.d(DEBUG_TAG, "⏸️ USB разрешение ещё не получено - KIOSK режим ОТКЛЮЧЕН")
        }
        // =====================================

        etName = findViewById(R.id.etName)
        btnRegister = findViewById(R.id.btnRegister)
        secretExitZone = findViewById(R.id.secretExitZone)

        // Setup secret exit zone (tap 5 times quickly)
        setupSecretExitZone()

        // Если имя уже вводили — подставим из prefs
        val saved = prefs.getString("player_name", "") ?: ""
        if (saved.isNotBlank()) etName.setText(saved)

        btnRegister.setOnClickListener {
            val name = etName.text?.toString()?.trim().orEmpty()
            if (name.isBlank()) {
                Toast.makeText(this, "Please enter your name", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // Сохраняем имя для всех последующих экранов
            prefs.edit().putString("player_name", name).apply()

            // Переход в авто-коннект (он пошлёт join с этим именем)
            // НЕ вызываем finish() чтобы можно было вернуться назад
            val i = Intent(this, OnlinePlayerActivity::class.java)
                .putExtra("PLAYER_NAME", name)
            startActivity(i)
        }
    }
    
    // ===================================================================
    // SECRET EXIT ZONE - Admin exit via hidden tap zone
    // ===================================================================
    
    private fun setupSecretExitZone() {
        secretExitZone.setOnClickListener {
            val currentTime = System.currentTimeMillis()
            
            // Reset counter if too much time passed since last tap
            if (currentTime - lastTapTime > TAP_TIMEOUT) {
                tapCount = 0
                Log.d(DEBUG_TAG, "🔄 Tap counter reset (timeout)")
            }
            
            tapCount++
            lastTapTime = currentTime
            
            Log.d(DEBUG_TAG, "👆 Secret zone tapped: $tapCount/$REQUIRED_TAPS")
            
            if (tapCount >= REQUIRED_TAPS) {
                // 5 taps detected - show admin password dialog
                Log.d(DEBUG_TAG, "🔓 5 taps detected - showing admin dialog")
                tapCount = 0 // Reset counter
                showAdminPasswordDialog()
            } else {
                // Show subtle feedback (optional - can comment out)
                Toast.makeText(
                    this, 
                    "👆 ${tapCount}/${REQUIRED_TAPS}", 
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        
        Log.d(DEBUG_TAG, "✅ Secret exit zone configured (top-right corner)")
    }
    
    // ===================================================================
    // KIOSK MODE FUNCTIONS - Keep Screen On + Lock Task Mode
    // ===================================================================
    
    private fun setupKioskMode() {
        Log.d(DEBUG_TAG, "🔒 Setting up Kiosk Mode (SignUpActivity)...")
        
        // 1. KEEP SCREEN ALWAYS ON (prevents screen timeout)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Log.d(DEBUG_TAG, "✅ Screen will stay on")
        
        // 2. UNLOCK SCREEN (if locked) - show activity over lockscreen
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            
            // Request dismiss keyguard (callback is optional)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            keyguardManager?.requestDismissKeyguard(this, null)
            Log.d(DEBUG_TAG, "✅ Keyguard dismiss requested")
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        Log.d(DEBUG_TAG, "✅ Screen unlock configured")
        
        // 3. LOCK TASK MODE SETUP (requires Device Owner setup via ADB)
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        val adminName = ComponentName(this, KioskAdminReceiver::class.java)
        
        // Only attempt Lock Task Mode if Device Owner is properly configured
        if (dpm != null && dpm.isDeviceOwnerApp(packageName)) {
            Log.d(DEBUG_TAG, "✅ This app is Device Owner - enabling Lock Task Mode")
            
            try {
                // FIRST: Whitelist this app for Lock Task Mode
                dpm.setLockTaskPackages(adminName, arrayOf(packageName))
                Log.d(DEBUG_TAG, "✅ App added to Lock Task whitelist")
                
                // THEN: Check if already in Lock Task Mode BEFORE calling startLockTask()
                val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val alreadyLocked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    activityManager?.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
                } else {
                    @Suppress("DEPRECATION")
                    activityManager?.isInLockTaskMode == true
                }
                
                if (!alreadyLocked) {
                    startLockTask()
                    Log.d(DEBUG_TAG, "✅ Lock Task Mode ENABLED - HOME/Recent buttons hidden")
                } else {
                    Log.d(DEBUG_TAG, "✅ Lock Task Mode already active")
                }
            } catch (e: IllegalStateException) {
                Log.e(DEBUG_TAG, "❌ Failed to start Lock Task Mode: ${e.message}", e)
            } catch (e: SecurityException) {
                Log.e(DEBUG_TAG, "❌ Security exception starting Lock Task Mode: ${e.message}", e)
            }
        } else {
            // Device Owner NOT configured - kiosk mode unavailable
            Log.w(DEBUG_TAG, "⚠️⚠️⚠️ NOT Device Owner - Lock Task Mode DISABLED ⚠️⚠️⚠️")
            Log.w(DEBUG_TAG, "⚠️ Tablets can EXIT via HOME/BACK buttons!")
            Log.w(DEBUG_TAG, "⚠️ Setup: adb shell dpm set-device-owner $packageName/.admin.KioskAdminReceiver")
            
            // Show visible warning to staff that kiosk mode is not active
            Toast.makeText(
                this, 
                "⚠️ KIOSK MODE DISABLED\nDevice Owner setup required!\nSee KIOSK_MODE_SETUP.md", 
                Toast.LENGTH_LONG
            ).show()
        }
        
        // 4. ENABLE FULLSCREEN IMMERSIVE MODE (hide system bars)
        enableFullscreenMode()
    }
    
    private fun enableFullscreenMode() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        )
        Log.d(DEBUG_TAG, "✅ Fullscreen immersive mode enabled")
    }
    
    override fun onBackPressed() {
        Log.d(DEBUG_TAG, "🔙 onBackPressed() called")
        // Show password dialog for admin exit
        showAdminPasswordDialog()
    }
    
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            Log.d(DEBUG_TAG, "🔙 BACK key pressed (onKeyDown)")
            // Show password dialog for admin exit
            showAdminPasswordDialog()
            return true // Consume the event
        }
        return super.onKeyDown(keyCode, event)
    }
    
    private fun showAdminPasswordDialog() {
        Log.d(DEBUG_TAG, "🔐 showAdminPasswordDialog() called")
        
        val builder = android.app.AlertDialog.Builder(this)
        builder.setTitle("Выход из Kiosk Mode")
        builder.setMessage("Введите пароль администратора:")
        builder.setCancelable(false) // Prevent dismissal by touching outside
        
        // Create password input field
        val input = android.widget.EditText(this)
        input.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        input.hint = "Пароль"
        builder.setView(input)
        
        // OK button - check password
        builder.setPositiveButton("OK") { dialog, _ ->
            val enteredPassword = input.text.toString()
            
            // Admin password (можно изменить на свой)
            val ADMIN_PASSWORD = "admin123"
            
            if (enteredPassword == ADMIN_PASSWORD) {
                Log.d(DEBUG_TAG, "✅ Correct admin password - exiting Kiosk Mode")
                Toast.makeText(this, "✅ Выход разрешён", Toast.LENGTH_SHORT).show()
                
                // Stop Lock Task Mode
                try {
                    stopLockTask()
                    Log.d(DEBUG_TAG, "✅ Lock Task Mode stopped")
                } catch (e: IllegalStateException) {
                    Log.w(DEBUG_TAG, "⚠️ Not in Lock Task Mode: ${e.message}")
                }
                
                // Exit application
                finish()
            } else {
                Log.w(DEBUG_TAG, "❌ Incorrect admin password")
                Toast.makeText(this, "❌ Неверный пароль!", Toast.LENGTH_SHORT).show()
            }
            dialog.dismiss()
        }
        
        // Cancel button
        builder.setNegativeButton("Отмена") { dialog, _ ->
            Log.d(DEBUG_TAG, "🔒 Admin exit cancelled")
            dialog.dismiss()
        }
        
        try {
            val dialog = builder.create()
            dialog.show()
            Log.d(DEBUG_TAG, "✅ Admin password dialog shown")
        } catch (e: Exception) {
            Log.e(DEBUG_TAG, "❌ Failed to show dialog: ${e.message}", e)
            Toast.makeText(this, "Ошибка показа диалога: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
    
    override fun onKeyLongPress(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            // Long press also shows password dialog
            showAdminPasswordDialog()
            return true
        }
        return super.onKeyLongPress(keyCode, event)
    }
    
    override fun onResume() {
        super.onResume()
        
        // Restore fullscreen immersive mode
        enableFullscreenMode()
        
        // Check and restart Lock Task Mode if needed (only if Device Owner configured)
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        if (dpm != null && dpm.isDeviceOwnerApp(packageName)) {
            try {
                val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val lockTaskModeState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    activityManager?.lockTaskModeState ?: ActivityManager.LOCK_TASK_MODE_NONE
                } else {
                    @Suppress("DEPRECATION")
                    if (activityManager?.isInLockTaskMode == true) ActivityManager.LOCK_TASK_MODE_LOCKED 
                    else ActivityManager.LOCK_TASK_MODE_NONE
                }
                
                if (lockTaskModeState == ActivityManager.LOCK_TASK_MODE_NONE) {
                    // Lock Task Mode not active - restart it
                    startLockTask()
                    Log.d(DEBUG_TAG, "🔒 Lock Task Mode restarted in onResume()")
                }
            } catch (e: IllegalStateException) {
                Log.e(DEBUG_TAG, "❌ Failed to restart Lock Task Mode in onResume(): ${e.message}", e)
            } catch (e: SecurityException) {
                Log.e(DEBUG_TAG, "❌ Security exception restarting Lock Task Mode: ${e.message}", e)
            }
        }
    }
    
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            // Restore fullscreen immersive mode when window regains focus
            enableFullscreenMode()
        }
    }
    
    // ===================================================================
    // END KIOSK MODE FUNCTIONS
    // ===================================================================
}
