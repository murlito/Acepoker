package com.example.acepoker.admin

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast

class KioskAdminReceiver : DeviceAdminReceiver() {
    
    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Log.d("KioskAdmin", "Device Admin enabled")
        Toast.makeText(context, "AcePoker Kiosk Mode enabled", Toast.LENGTH_SHORT).show()
    }
    
    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Log.d("KioskAdmin", "Device Admin disabled")
        Toast.makeText(context, "AcePoker Kiosk Mode disabled", Toast.LENGTH_SHORT).show()
    }
    
    override fun onLockTaskModeEntering(context: Context, intent: Intent, pkg: String) {
        super.onLockTaskModeEntering(context, intent, pkg)
        Log.d("KioskAdmin", "Lock Task Mode entering: $pkg")
        Toast.makeText(context, "Kiosk Mode locked", Toast.LENGTH_SHORT).show()
    }
    
    override fun onLockTaskModeExiting(context: Context, intent: Intent) {
        super.onLockTaskModeExiting(context, intent)
        Log.d("KioskAdmin", "Lock Task Mode exiting")
        Toast.makeText(context, "Kiosk Mode unlocked", Toast.LENGTH_SHORT).show()
    }
}
