package com.example.pokerdealer.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.pokerdealer.R

class DealerDashboardActivity : AppCompatActivity() {

    private lateinit var etName: EditText
    private lateinit var etPort: EditText
    private lateinit var btnStart: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dealer_dashboard)

        etName = findViewById(R.id.etName)
        etPort = findViewById(R.id.etPort)
        btnStart = findViewById(R.id.btnStart)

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
}