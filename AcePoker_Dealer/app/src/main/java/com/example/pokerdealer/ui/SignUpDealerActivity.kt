package com.example.pokerdealer.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.pokerdealer.R
import com.example.pokerdealer.api.AcePokerApi
import com.example.pokerdealer.api.ServerConfig
import kotlinx.coroutines.launch

class SignUpDealerActivity : AppCompatActivity() {

    private lateinit var tvTitle: TextView
    private lateinit var etDealerName: EditText
    private lateinit var etPassword: EditText
    private lateinit var btnSignIn: Button
    private lateinit var btnRegister: Button
    private lateinit var tvSwitchMode: TextView
    
    private var isLoginMode = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_up_dealer)

        ServerConfig.initApi(this)

        tvTitle = findViewById(R.id.tvTitle)
        etDealerName = findViewById(R.id.etDealerName)
        etPassword = findViewById(R.id.etPassword)
        btnSignIn = findViewById(R.id.btnSignIn)
        btnRegister = findViewById(R.id.btnRegister)
        tvSwitchMode = findViewById(R.id.tvSwitchMode)

        updateUIForMode()

        btnSignIn.setOnClickListener {
            val name = etDealerName.text?.toString()?.trim().orEmpty()
            val pass = etPassword.text?.toString()?.trim().orEmpty()
            
            if (name.isBlank() || pass.isBlank()) {
                Toast.makeText(this, "Введите имя и пароль", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            
            btnSignIn.isEnabled = false
            lifecycleScope.launch {
                val result = AcePokerApi.loginDealer(name, pass)
                btnSignIn.isEnabled = true
                
                if (result.success && result.data != null) {
                    ServerConfig.setDealerId(this@SignUpDealerActivity, result.data.id)
                    ServerConfig.setDealerName(this@SignUpDealerActivity, result.data.username)
                    Toast.makeText(this@SignUpDealerActivity, "Добро пожаловать, ${result.data.username}!", Toast.LENGTH_SHORT).show()
                    goToTable(result.data.username, result.data.id)
                } else {
                    Toast.makeText(this@SignUpDealerActivity, result.error ?: "Ошибка входа", Toast.LENGTH_SHORT).show()
                }
            }
        }
        
        btnRegister.setOnClickListener {
            val name = etDealerName.text?.toString()?.trim().orEmpty()
            val pass = etPassword.text?.toString()?.trim().orEmpty()
            
            if (name.isBlank()) {
                Toast.makeText(this, "Введите имя дилера", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (pass.length < 4) {
                Toast.makeText(this, "Пароль минимум 4 символа", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            
            btnRegister.isEnabled = false
            lifecycleScope.launch {
                val result = AcePokerApi.registerDealer(name, pass)
                btnRegister.isEnabled = true
                
                if (result.success && result.data != null) {
                    ServerConfig.setDealerId(this@SignUpDealerActivity, result.data.id)
                    ServerConfig.setDealerName(this@SignUpDealerActivity, result.data.username)
                    Toast.makeText(this@SignUpDealerActivity, "Дилер ${result.data.username} зарегистрирован!", Toast.LENGTH_SHORT).show()
                    goToTable(result.data.username, result.data.id)
                } else {
                    Toast.makeText(this@SignUpDealerActivity, result.error ?: "Ошибка регистрации", Toast.LENGTH_SHORT).show()
                }
            }
        }
        
        tvSwitchMode.setOnClickListener {
            isLoginMode = !isLoginMode
            updateUIForMode()
        }
        
        tvTitle.setOnLongClickListener {
            showServerSettings()
            true
        }
    }
    
    private fun showServerSettings() {
        val editText = EditText(this).apply {
            setText(ServerConfig.getServerUrl(this@SignUpDealerActivity))
            hint = "http://192.168.1.100:3000"
        }
        
        AlertDialog.Builder(this)
            .setTitle("Адрес сервера")
            .setView(editText)
            .setPositiveButton("Сохранить") { _, _ ->
                val url = editText.text.toString().trim()
                if (url.isNotBlank()) {
                    ServerConfig.setServerUrl(this, url)
                    Toast.makeText(this, "Сервер: $url", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }
    
    private fun updateUIForMode() {
        if (isLoginMode) {
            tvTitle.text = "Вход дилера"
            btnSignIn.visibility = View.VISIBLE
            btnRegister.visibility = View.GONE
            tvSwitchMode.text = "Нет аккаунта? Зарегистрируйтесь"
        } else {
            tvTitle.text = "Регистрация дилера"
            btnSignIn.visibility = View.GONE
            btnRegister.visibility = View.VISIBLE
            tvSwitchMode.text = "Уже есть аккаунт? Войдите"
        }
    }
    
    private fun goToTable(dealerName: String, dealerId: Int) {
        val intent = Intent(this, TableActivity::class.java)
            .putExtra("DEALER_NAME", dealerName)
            .putExtra("DEALER_ID", dealerId)
            .putExtra("PORT", 49377)
        startActivity(intent)
        finish()
    }
}
