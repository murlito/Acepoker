package com.example.pokerdealer.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.pokerdealer.R
import com.example.pokerdealer.auth.DealerAuthManager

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
            
            val result = DealerAuthManager.login(this, name, pass)
            result.fold(
                onSuccess = { dealer ->
                    Toast.makeText(this, "Добро пожаловать, ${dealer.username}!", Toast.LENGTH_SHORT).show()
                    goToTable(dealer.username)
                },
                onFailure = { error ->
                    Toast.makeText(this, error.message, Toast.LENGTH_SHORT).show()
                }
            )
        }
        
        btnRegister.setOnClickListener {
            val name = etDealerName.text?.toString()?.trim().orEmpty()
            val pass = etPassword.text?.toString()?.trim().orEmpty()
            
            val result = DealerAuthManager.register(this, name, pass)
            result.fold(
                onSuccess = { dealer ->
                    Toast.makeText(this, "Дилер ${dealer.username} зарегистрирован!", Toast.LENGTH_SHORT).show()
                    DealerAuthManager.setCurrentDealer(this, dealer.username)
                    goToTable(dealer.username)
                },
                onFailure = { error ->
                    Toast.makeText(this, error.message, Toast.LENGTH_SHORT).show()
                }
            )
        }
        
        tvSwitchMode.setOnClickListener {
            isLoginMode = !isLoginMode
            updateUIForMode()
        }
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
    
    private fun goToTable(dealerName: String) {
        val intent = Intent(this, TableActivity::class.java)
            .putExtra("DEALER_NAME", dealerName)
            .putExtra("PORT", 49377)
        startActivity(intent)
        finish()
    }
}
