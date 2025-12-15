package com.example.pokerdealer.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.pokerdealer.R

class SignUpDealerActivity : AppCompatActivity() {

    private lateinit var tvTitle: TextView
    private lateinit var etDealerName: EditText
    private lateinit var btnSignIn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_up_dealer)

        tvTitle = findViewById(R.id.tvTitle)
        etDealerName = findViewById(R.id.etDealerName)
        btnSignIn = findViewById(R.id.btnSignIn)

        tvTitle.text = "Введите имя дилера"

        btnSignIn.setOnClickListener {
            val name = etDealerName.text?.toString()?.trim().orEmpty()
            
            if (name.isBlank()) {
                Toast.makeText(this, "Введите имя дилера", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            
            goToTable(name)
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
