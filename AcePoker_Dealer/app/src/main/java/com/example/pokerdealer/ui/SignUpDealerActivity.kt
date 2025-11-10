package com.example.pokerdealer.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.pokerdealer.R

class SignUpDealerActivity : AppCompatActivity() {

    private lateinit var etDealerName: EditText
    private lateinit var etPassword: EditText
    private lateinit var btnSignIn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_up_dealer)

        etDealerName = findViewById(R.id.etDealerName)
        etPassword   = findViewById(R.id.etPassword)
        btnSignIn    = findViewById(R.id.btnSignIn)

        // Если уже вводили — подставим сохранённое имя дилера
        val prefs = getSharedPreferences("pokerdealer", MODE_PRIVATE)
        val savedName = prefs.getString("dealer_name", "") ?: ""
        if (savedName.isNotBlank()) etDealerName.setText(savedName)

        btnSignIn.setOnClickListener {
            val name = etDealerName.text?.toString()?.trim().orEmpty()
            val pass = etPassword.text?.toString()?.trim().orEmpty()

            if (name.isBlank()) {
                Toast.makeText(this, "Enter dealer name", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            // Пароль сейчас временный — можешь добавить свою проверку
            if (pass.isBlank()) {
                Toast.makeText(this, "Enter password", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // Запоминаем имя
            prefs.edit().putString("dealer_name", name).apply()

            // Переход к столу дилера
            val i = Intent(this, TableActivity::class.java)
                .putExtra("DEALER_NAME", name)
                // Порт можно менять по необходимости
                .putExtra("PORT", 49377)
            startActivity(i)
            finish()
        }
    }
}
