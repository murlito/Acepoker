package com.example.acepoker.ui

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.example.acepoker.R
import com.example.acepoker.admin.AcePokerDeviceAdmin
import android.content.Intent
import android.util.Log

class SignUpActivity : AppCompatActivity() {

    private lateinit var etName: EditText
    private lateinit var btnRegister: Button
    
    private var isLockTaskActive = false
    private var devicePolicyManager: DevicePolicyManager? = null
    private var adminComponentName: ComponentName? = null
    
    companion object {
        private const val DEBUG_TAG = "POKER_DEBUG"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        
        setContentView(R.layout.activity_sign_up)
        
        Log.d(DEBUG_TAG, "✅ SignUpActivity started")
        
        setupImmersiveMode()
        setupKioskSecurity()
        
        val prefs = getSharedPreferences("acepoker", MODE_PRIVATE)

        etName = findViewById(R.id.etName)
        btnRegister = findViewById(R.id.btnRegister)

        val saved = prefs.getString("player_name", "") ?: ""
        if (saved.isNotBlank()) etName.setText(saved)

        btnRegister.setOnClickListener {
            val name = etName.text?.toString()?.trim().orEmpty()
            if (name.isBlank()) {
                Toast.makeText(this, "Please enter your name", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            prefs.edit().putString("player_name", name).apply()

            val i = Intent(this, OnlinePlayerActivity::class.java)
                .putExtra("PLAYER_NAME", name)
            startActivity(i)
        }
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
        Log.d(DEBUG_TAG, "🔒 Setting up Kiosk security in SignUpActivity...")
        
        devicePolicyManager = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        adminComponentName = AcePokerDeviceAdmin.getComponentName(this)
        
        val isDeviceOwner = devicePolicyManager?.isDeviceOwnerApp(packageName) ?: false
        Log.d(DEBUG_TAG, "   📱 Is Device Owner: $isDeviceOwner")
        
        if (isDeviceOwner) {
            setupDeviceOwnerLockTask()
        } else {
            Log.d(DEBUG_TAG, "   ⚠️ Not Device Owner - using basic immersive mode only")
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
            Log.d(DEBUG_TAG, "✅ Lock Task packages whitelisted")
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    dpm.clearUserRestriction(admin, android.os.UserManager.DISALLOW_CREATE_WINDOWS)
                } catch (e: Exception) {
                    Log.w(DEBUG_TAG, "⚠️ Could not clear DISALLOW_CREATE_WINDOWS")
                }
            }
            
            startLockTask()
            isLockTaskActive = true
            
            Log.d(DEBUG_TAG, "🔒 DEVICE OWNER KIOSK MODE ACTIVATED in SignUpActivity!")
            
        } catch (e: Exception) {
            Log.e(DEBUG_TAG, "❌ Failed to setup Lock Task Mode: ${e.message}", e)
        }
    }
    
    private fun stopLockTaskIfActive() {
        if (isLockTaskActive) {
            try {
                stopLockTask()
                isLockTaskActive = false
                Log.d(DEBUG_TAG, "🔓 Lock Task Mode stopped")
            } catch (e: Exception) {
                Log.e(DEBUG_TAG, "❌ Failed to stop Lock Task: ${e.message}", e)
            }
        }
    }
    
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        Log.d(DEBUG_TAG, "⚠️ Back button pressed in SignUpActivity")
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
                Log.d(DEBUG_TAG, "✅ Correct PIN - allowing exit")
                Toast.makeText(this, "✅ Выход разрешен", Toast.LENGTH_SHORT).show()
                stopLockTaskIfActive()
                finishAffinity()
            } else {
                Log.w(DEBUG_TAG, "❌ Incorrect PIN")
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
            Log.e(DEBUG_TAG, "❌ Failed to show exit dialog: ${e.message}", e)
        }
    }
}
