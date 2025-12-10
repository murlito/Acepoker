package com.example.pokerdealer.api

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object AcePokerApi {
    private const val TAG = "AcePokerApi"
    
    var serverUrl = "http://192.168.1.100:3000"
    
    data class ApiResult<T>(
        val success: Boolean,
        val data: T? = null,
        val error: String? = null
    )
    
    data class Dealer(
        val id: Int,
        val username: String
    )
    
    data class Tip(
        val id: Int,
        val dealerId: Int,
        val playerName: String,
        val amount: Int,
        val approved: Boolean
    )
    
    data class TipSummary(
        val dealerName: String,
        val tipCount: Int,
        val totalAmount: Int
    )
    
    private suspend fun httpRequest(
        endpoint: String,
        method: String = "GET",
        body: JSONObject? = null
    ): String? = withContext(Dispatchers.IO) {
        try {
            val url = URL("$serverUrl$endpoint")
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = method
            connection.setRequestProperty("Content-Type", "application/json")
            connection.connectTimeout = 10000
            connection.readTimeout = 10000
            
            if (body != null && (method == "POST" || method == "PUT")) {
                connection.doOutput = true
                OutputStreamWriter(connection.outputStream).use { writer ->
                    writer.write(body.toString())
                    writer.flush()
                }
            }
            
            val responseCode = connection.responseCode
            val inputStream = if (responseCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            
            val response = BufferedReader(InputStreamReader(inputStream)).use { reader ->
                reader.readText()
            }
            
            connection.disconnect()
            response
        } catch (e: Exception) {
            Log.e(TAG, "HTTP request failed: ${e.message}")
            null
        }
    }
    
    suspend fun registerDealer(username: String, password: String): ApiResult<Dealer> {
        val body = JSONObject().apply {
            put("username", username)
            put("password", password)
        }
        
        val response = httpRequest("/api/dealers/register", "POST", body)
            ?: return ApiResult(false, error = "Нет связи с сервером")
        
        return try {
            val json = JSONObject(response)
            if (json.optBoolean("success")) {
                val dealer = json.getJSONObject("dealer")
                ApiResult(true, Dealer(
                    id = dealer.getInt("id"),
                    username = dealer.getString("username")
                ))
            } else {
                ApiResult(false, error = json.optString("error", "Ошибка регистрации"))
            }
        } catch (e: Exception) {
            ApiResult(false, error = e.message)
        }
    }
    
    suspend fun loginDealer(username: String, password: String): ApiResult<Dealer> {
        val body = JSONObject().apply {
            put("username", username)
            put("password", password)
        }
        
        val response = httpRequest("/api/dealers/login", "POST", body)
            ?: return ApiResult(false, error = "Нет связи с сервером")
        
        return try {
            val json = JSONObject(response)
            if (json.optBoolean("success")) {
                val dealer = json.getJSONObject("dealer")
                ApiResult(true, Dealer(
                    id = dealer.getInt("id"),
                    username = dealer.getString("username")
                ))
            } else {
                ApiResult(false, error = json.optString("error", "Ошибка входа"))
            }
        } catch (e: Exception) {
            ApiResult(false, error = e.message)
        }
    }
    
    suspend fun addTip(dealerId: Int, playerName: String, amount: Int, approved: Boolean): ApiResult<Tip> {
        val body = JSONObject().apply {
            put("dealer_id", dealerId)
            put("player_name", playerName)
            put("amount", amount)
            put("approved", approved)
        }
        
        val response = httpRequest("/api/tips/add", "POST", body)
            ?: return ApiResult(false, error = "Нет связи с сервером")
        
        return try {
            val json = JSONObject(response)
            if (json.optBoolean("success")) {
                val tip = json.getJSONObject("tip")
                ApiResult(true, Tip(
                    id = tip.getInt("id"),
                    dealerId = tip.getInt("dealer_id"),
                    playerName = tip.getString("player_name"),
                    amount = tip.getInt("amount"),
                    approved = tip.getBoolean("approved")
                ))
            } else {
                ApiResult(false, error = json.optString("error", "Ошибка сохранения"))
            }
        } catch (e: Exception) {
            ApiResult(false, error = e.message)
        }
    }
    
    suspend fun getTodaySummary(): ApiResult<List<TipSummary>> {
        val response = httpRequest("/api/tips/today-summary")
            ?: return ApiResult(false, error = "Нет связи с сервером")
        
        return try {
            val array = JSONArray(response)
            val summaries = mutableListOf<TipSummary>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                summaries.add(TipSummary(
                    dealerName = obj.getString("dealer_name"),
                    tipCount = obj.getInt("tip_count"),
                    totalAmount = obj.getInt("total_amount")
                ))
            }
            ApiResult(true, summaries)
        } catch (e: Exception) {
            ApiResult(false, error = e.message)
        }
    }
    
    suspend fun saveHand(
        dealerId: Int,
        tableName: String,
        blinds: String,
        players: List<Map<String, Any>>,
        actions: List<Map<String, Any>>,
        communityCards: List<Map<String, String>>?
    ): ApiResult<String> {
        val body = JSONObject().apply {
            put("dealer_id", dealerId)
            put("table_name", tableName)
            put("blinds", blinds)
            put("players", JSONArray().apply {
                players.forEach { put(JSONObject(it)) }
            })
            put("actions", JSONArray().apply {
                actions.forEach { put(JSONObject(it)) }
            })
            communityCards?.let {
                put("community_cards", JSONArray().apply {
                    it.forEach { put(JSONObject(it)) }
                })
            }
        }
        
        val response = httpRequest("/api/hands/save", "POST", body)
            ?: return ApiResult(false, error = "Нет связи с сервером")
        
        return try {
            val json = JSONObject(response)
            if (json.optBoolean("success")) {
                ApiResult(true, json.getString("hand_id"))
            } else {
                ApiResult(false, error = json.optString("error", "Ошибка сохранения"))
            }
        } catch (e: Exception) {
            ApiResult(false, error = e.message)
        }
    }
    
    suspend fun getPlayerHands(playerName: String, limit: Int = 50): ApiResult<JSONArray> {
        val response = httpRequest("/api/hands/player/$playerName?limit=$limit")
            ?: return ApiResult(false, error = "Нет связи с сервером")
        
        return try {
            val array = JSONArray(response)
            ApiResult(true, array)
        } catch (e: Exception) {
            ApiResult(false, error = e.message)
        }
    }
    
    suspend fun getPlayerStats(playerName: String): ApiResult<JSONObject> {
        val response = httpRequest("/api/hands/stats/$playerName")
            ?: return ApiResult(false, error = "Нет связи с сервером")
        
        return try {
            val json = JSONObject(response)
            ApiResult(true, json)
        } catch (e: Exception) {
            ApiResult(false, error = e.message)
        }
    }
}
