package com.example.pokerdealer.auth

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

data class Dealer(
    val username: String,
    val passwordHash: String,
    val createdAt: Long = System.currentTimeMillis()
)

object DealerAuthManager {
    private const val PREFS_NAME = "dealer_auth"
    private const val KEY_DEALERS = "dealers"
    private const val KEY_CURRENT_DEALER = "current_dealer"
    
    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    
    private fun hashPassword(password: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(password.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
    
    private fun loadDealers(context: Context): MutableList<Dealer> {
        val prefs = getPrefs(context)
        val json = prefs.getString(KEY_DEALERS, "[]") ?: "[]"
        val dealers = mutableListOf<Dealer>()
        
        try {
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                dealers.add(Dealer(
                    username = obj.getString("username"),
                    passwordHash = obj.getString("passwordHash"),
                    createdAt = obj.optLong("createdAt", 0)
                ))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        
        return dealers
    }
    
    private fun saveDealers(context: Context, dealers: List<Dealer>) {
        val array = JSONArray()
        dealers.forEach { dealer ->
            val obj = JSONObject().apply {
                put("username", dealer.username)
                put("passwordHash", dealer.passwordHash)
                put("createdAt", dealer.createdAt)
            }
            array.put(obj)
        }
        
        getPrefs(context).edit()
            .putString(KEY_DEALERS, array.toString())
            .apply()
    }
    
    fun isUsernameTaken(context: Context, username: String): Boolean {
        val dealers = loadDealers(context)
        return dealers.any { it.username.equals(username, ignoreCase = true) }
    }
    
    fun register(context: Context, username: String, password: String): Result<Dealer> {
        if (username.isBlank()) {
            return Result.failure(Exception("Введите имя дилера"))
        }
        if (password.length < 4) {
            return Result.failure(Exception("Пароль минимум 4 символа"))
        }
        if (isUsernameTaken(context, username)) {
            return Result.failure(Exception("Дилер '$username' уже зарегистрирован"))
        }
        
        val dealer = Dealer(
            username = username.trim(),
            passwordHash = hashPassword(password)
        )
        
        val dealers = loadDealers(context)
        dealers.add(dealer)
        saveDealers(context, dealers)
        
        return Result.success(dealer)
    }
    
    fun login(context: Context, username: String, password: String): Result<Dealer> {
        if (username.isBlank()) {
            return Result.failure(Exception("Введите имя дилера"))
        }
        if (password.isBlank()) {
            return Result.failure(Exception("Введите пароль"))
        }
        
        val dealers = loadDealers(context)
        val dealer = dealers.find { it.username.equals(username, ignoreCase = true) }
        
        if (dealer == null) {
            return Result.failure(Exception("Дилер '$username' не найден"))
        }
        
        if (dealer.passwordHash != hashPassword(password)) {
            return Result.failure(Exception("Неверный пароль"))
        }
        
        setCurrentDealer(context, dealer.username)
        return Result.success(dealer)
    }
    
    fun setCurrentDealer(context: Context, username: String) {
        getPrefs(context).edit()
            .putString(KEY_CURRENT_DEALER, username)
            .apply()
    }
    
    fun getCurrentDealer(context: Context): String? {
        return getPrefs(context).getString(KEY_CURRENT_DEALER, null)
    }
    
    fun logout(context: Context) {
        getPrefs(context).edit()
            .remove(KEY_CURRENT_DEALER)
            .apply()
    }
    
    fun getAllDealers(context: Context): List<Dealer> {
        return loadDealers(context)
    }
    
    fun deleteDealer(context: Context, username: String): Boolean {
        val dealers = loadDealers(context)
        val removed = dealers.removeAll { it.username.equals(username, ignoreCase = true) }
        if (removed) {
            saveDealers(context, dealers)
        }
        return removed
    }
}
