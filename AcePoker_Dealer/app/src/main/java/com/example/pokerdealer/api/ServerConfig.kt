package com.example.pokerdealer.api

import android.content.Context
import android.content.SharedPreferences

object ServerConfig {
    private const val PREFS_NAME = "server_config"
    private const val KEY_SERVER_URL = "server_url"
    private const val KEY_DEALER_ID = "dealer_id"
    private const val KEY_DEALER_NAME = "dealer_name"
    
    private const val DEFAULT_SERVER_URL = "http://192.168.1.100:3000"
    
    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    
    fun getServerUrl(context: Context): String {
        return getPrefs(context).getString(KEY_SERVER_URL, DEFAULT_SERVER_URL) ?: DEFAULT_SERVER_URL
    }
    
    fun setServerUrl(context: Context, url: String) {
        getPrefs(context).edit().putString(KEY_SERVER_URL, url).apply()
        AcePokerApi.serverUrl = url
    }
    
    fun getDealerId(context: Context): Int {
        return getPrefs(context).getInt(KEY_DEALER_ID, -1)
    }
    
    fun setDealerId(context: Context, id: Int) {
        getPrefs(context).edit().putInt(KEY_DEALER_ID, id).apply()
    }
    
    fun getDealerName(context: Context): String? {
        return getPrefs(context).getString(KEY_DEALER_NAME, null)
    }
    
    fun setDealerName(context: Context, name: String) {
        getPrefs(context).edit().putString(KEY_DEALER_NAME, name).apply()
    }
    
    fun isLoggedIn(context: Context): Boolean {
        return getDealerId(context) > 0
    }
    
    fun logout(context: Context) {
        getPrefs(context).edit()
            .remove(KEY_DEALER_ID)
            .remove(KEY_DEALER_NAME)
            .apply()
    }
    
    fun initApi(context: Context) {
        AcePokerApi.serverUrl = getServerUrl(context)
    }
}
