package com.example.acepoker.ui

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.acepoker.R
import android.content.Intent
import android.util.Log

class SignUpActivity : AppCompatActivity() {

    private lateinit var etName: EditText
    private lateinit var btnRegister: Button
    
    companion object {
        private const val DEBUG_TAG = "POKER_DEBUG"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_up)
        
        Log.d(DEBUG_TAG, "✅ SignUpActivity started - KIOSK MODE DISABLED")
        
        val prefs = getSharedPreferences("acepoker", MODE_PRIVATE)

        etName = findViewById(R.id.etName)
        btnRegister = findViewById(R.id.btnRegister)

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

            // Переход в авто-коннект
            val i = Intent(this, OnlinePlayerActivity::class.java)
                .putExtra("PLAYER_NAME", name)
            startActivity(i)
        }
    }
}
