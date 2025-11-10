package com.example.pokerdealer

import android.app.Application
import android.content.Intent
import android.util.Log
import com.example.pokerdealer.ui.CrashActivity

class PokerDealerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Log.d("PokerDealerApp", "Application started")

        // Show a crash screen instead of silent close
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            Log.e("PokerDealerApp", "FATAL in ${t.name}", e)
            val it = Intent(this, CrashActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("trace", Log.getStackTraceString(e))
            startActivity(it)
            try { Thread.sleep(400) } catch (_: Exception) {}
        }
    }
}
