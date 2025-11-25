package com.example.acepoker.ui

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.acepoker.R
import com.example.acepoker.admin.KioskAdminReceiver

class ReleaseDeviceOwnerActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var btnRelease: Button
    private lateinit var btnExit: Button
    
    companion object {
        private const val TAG = "ReleaseDeviceOwner"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_release_device_owner)
        
        tvStatus = findViewById(R.id.tvStatus)
        btnRelease = findViewById(R.id.btnRelease)
        btnExit = findViewById(R.id.btnExit)
        
        checkDeviceOwnerStatus()
        
        btnRelease.setOnClickListener {
            releaseDeviceOwner()
        }
        
        btnExit.setOnClickListener {
            finish()
        }
    }
    
    private fun checkDeviceOwnerStatus() {
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        
        if (dpm == null) {
            tvStatus.text = "❌ Ошибка: DevicePolicyManager не доступен"
            btnRelease.isEnabled = false
            return
        }
        
        val isDeviceOwner = dpm.isDeviceOwnerApp(packageName)
        
        if (isDeviceOwner) {
            tvStatus.text = """
                ⚠️ ВНИМАНИЕ!
                
                Это приложение установлено как Device Owner.
                
                Это блокирует удаление приложения через настройки Android.
                
                Нажмите кнопку ниже чтобы СНЯТЬ статус Device Owner.
                
                После этого вы сможете удалить приложение обычным способом.
            """.trimIndent()
            btnRelease.isEnabled = true
            Log.d(TAG, "✅ App IS Device Owner - user can release it")
        } else {
            tvStatus.text = """
                ✅ Всё в порядке!
                
                Приложение НЕ является Device Owner.
                
                Вы можете удалить его через:
                Настройки → Приложения → AcePoker → Удалить
            """.trimIndent()
            btnRelease.isEnabled = false
            btnRelease.text = "Уже снято"
            Log.d(TAG, "ℹ️ App is NOT Device Owner - nothing to release")
        }
    }
    
    private fun releaseDeviceOwner() {
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        
        if (dpm == null) {
            Toast.makeText(this, "❌ Ошибка: DevicePolicyManager не доступен", Toast.LENGTH_LONG).show()
            return
        }
        
        if (!dpm.isDeviceOwnerApp(packageName)) {
            Toast.makeText(this, "ℹ️ Приложение не является Device Owner", Toast.LENGTH_SHORT).show()
            checkDeviceOwnerStatus() // Refresh status
            return
        }
        
        try {
            val adminComponent = ComponentName(this, KioskAdminReceiver::class.java)
            
            Log.d(TAG, "🔓 Attempting to clear Device Owner status...")
            dpm.clearDeviceOwnerApp(packageName)
            Log.d(TAG, "✅ Device Owner status CLEARED successfully!")
            
            Toast.makeText(
                this,
                "✅ Device Owner статус снят!\n\nТеперь вы можете удалить приложение через:\nНастройки → Приложения → AcePoker → Удалить",
                Toast.LENGTH_LONG
            ).show()
            
            // Refresh status display
            checkDeviceOwnerStatus()
            
        } catch (e: SecurityException) {
            Log.e(TAG, "❌ SecurityException clearing Device Owner: ${e.message}", e)
            Toast.makeText(
                this,
                "❌ Ошибка безопасности: ${e.message}\n\nПопробуйте через ADB:\nadb shell dpm remove-active-admin ${packageName}/.admin.KioskAdminReceiver",
                Toast.LENGTH_LONG
            ).show()
        } catch (e: Exception) {
            Log.e(TAG, "❌ Exception clearing Device Owner: ${e.message}", e)
            Toast.makeText(
                this,
                "❌ Ошибка: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
