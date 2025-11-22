package com.example.pokerdealer.ui

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.pokerdealer.R

class DealerDashboardActivity : AppCompatActivity() {

    private lateinit var etName: EditText
    private lateinit var etPort: EditText
    private lateinit var btnStart: Button
    private lateinit var secretExitZone: View
    
    // Secret exit zone tap tracking
    private var tapCount = 0
    private var lastTapTime = 0L
    private val TAP_TIMEOUT = 3000L
    private val REQUIRED_TAPS = 5
    private val TAG = "DealerDashboard"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dealer_dashboard)

        etName = findViewById(R.id.etName)
        etPort = findViewById(R.id.etPort)
        btnStart = findViewById(R.id.btnStart)
        secretExitZone = findViewById(R.id.secretExitZone)

        // Setup secret exit zone (tap 5 times quickly)
        setupSecretExitZone()

        etPort.setText("49377")

        btnStart.setOnClickListener {
            val name = etName.text.toString().trim()
            if (name.isEmpty()) {
                Toast.makeText(this, "Please enter dealer name", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val port = etPort.text.toString().toIntOrNull() ?: 49377
            if (port !in 1024..65535) {
                Toast.makeText(this, "Invalid port. Using default port 49377", Toast.LENGTH_SHORT).show()
            }

            val intent = Intent(this, TableActivity::class.java).apply {
                putExtra("DEALER_NAME", name)
                putExtra("PORT", port)
            }
            startActivity(intent)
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
                Log.d(TAG, "🔄 Tap counter reset (timeout)")
            }
            
            tapCount++
            lastTapTime = currentTime
            
            Log.d(TAG, "👆 Secret zone tapped: $tapCount/$REQUIRED_TAPS")
            
            if (tapCount >= REQUIRED_TAPS) {
                // 5 taps detected - show admin password dialog
                Log.d(TAG, "🔓 5 taps detected - showing admin dialog")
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
        
        Log.d(TAG, "✅ Secret exit zone configured (top-right corner)")
    }
    
    private fun showAdminPasswordDialog() {
        Log.d(TAG, "🔐 showAdminPasswordDialog() called")
        
        val builder = android.app.AlertDialog.Builder(this)
        builder.setTitle("Выход из приложения")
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
                Log.d(TAG, "✅ Correct admin password - exiting application")
                Toast.makeText(this, "✅ Выход разрешён", Toast.LENGTH_SHORT).show()
                
                // Exit application
                finishAffinity() // Close all activities
            } else {
                Log.w(TAG, "❌ Incorrect admin password")
                Toast.makeText(this, "❌ Неверный пароль!", Toast.LENGTH_SHORT).show()
            }
            dialog.dismiss()
        }
        
        // Cancel button
        builder.setNegativeButton("Отмена") { dialog, _ ->
            Log.d(TAG, "🔒 Admin exit cancelled")
            dialog.dismiss()
        }
        
        try {
            val dialog = builder.create()
            dialog.show()
            Log.d(TAG, "✅ Admin password dialog shown")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to show dialog: ${e.message}", e)
            Toast.makeText(this, "Ошибка показа диалога: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
