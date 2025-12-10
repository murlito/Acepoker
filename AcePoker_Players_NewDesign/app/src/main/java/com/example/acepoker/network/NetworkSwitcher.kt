package com.example.acepoker.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log

/**
 * Управление переключением сети с WiFi на LAN (Ethernet)
 * 
 * ПРАВИЛЬНЫЙ ПОДХОД для Android 10+:
 * - НЕ отключаем WiFi принудительно (это deprecated и заблокировано)
 * - Используем ConnectivityManager.requestNetwork() для запроса Ethernet
 * - Привязываем процесс к Ethernet через bindProcessToNetwork()
 * - WebSocket соединение автоматически переключится на новую сеть
 */
class NetworkSwitcher(private val context: Context) {
    
    private val connectivityManager: ConnectivityManager? by lazy {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    }
    
    private var ethernetNetwork: Network? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    
    /**
     * Проверяет, доступен ли Ethernet (LAN) среди ВСЕХ сетей
     * ПРАВИЛЬНАЯ проверка - смотрим все networks, не только active
     */
    fun isEthernetAvailable(): Boolean {
        val connectivityManager = this.connectivityManager ?: return false
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            // Проверяем ВСЕ сети, не только активную
            val allNetworks = connectivityManager.allNetworks
            for (network in allNetworks) {
                val capabilities = connectivityManager.getNetworkCapabilities(network)
                if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true) {
                    ethernetNetwork = network
                    Log.d(TAG, "✅ Ethernet найден среди доступных сетей")
                    return true
                }
            }
            return false
        } else {
            @Suppress("DEPRECATION")
            val allNetworkInfo = connectivityManager.allNetworkInfo
            for (info in allNetworkInfo) {
                @Suppress("DEPRECATION")
                if (info.type == ConnectivityManager.TYPE_ETHERNET && info.isConnected) {
                    return true
                }
            }
            return false
        }
    }
    
    /**
     * Проверяет, подключен ли WiFi
     */
    fun isWifiConnected(): Boolean {
        val connectivityManager = this.connectivityManager ?: return false
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = connectivityManager.activeNetwork ?: return false
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
            return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        } else {
            @Suppress("DEPRECATION")
            val networkInfo = connectivityManager.activeNetworkInfo
            @Suppress("DEPRECATION")
            return networkInfo?.type == ConnectivityManager.TYPE_WIFI
        }
    }
    
    /**
     * Переключается на LAN (Ethernet) БЕЗ отключения WiFi
     * 
     * СОВРЕМЕННЫЙ ПОДХОД для Android 10+:
     * 1. Запрашиваем Ethernet network через NetworkRequest
     * 2. Привязываем процесс к Ethernet через bindProcessToNetwork()
     * 3. Все новые соединения (включая WebSocket) автоматически используют Ethernet
     * 4. WiFi остается включенным как fallback
     * 
     * @param onSuccess Callback при успешном переключении
     * @param onFailure Callback при ошибке
     */
    fun switchToLAN(onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        Log.d(TAG, "🔄 Попытка переключения на LAN (современный подход)...")
        
        val connectivityManager = this.connectivityManager
        if (connectivityManager == null) {
            val error = "ConnectivityManager недоступен"
            Log.e(TAG, "❌ $error")
            onFailure(error)
            return
        }
        
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            val error = "Android версия < 6.0 не поддерживает современный API"
            Log.e(TAG, "❌ $error")
            onFailure(error)
            return
        }
        
        // КРИТИЧНО: Отменяем предыдущий callback если был (предотвращаем memory leak)
        networkCallback?.let {
            try {
                connectivityManager.unregisterNetworkCallback(it)
                Log.d(TAG, "🧹 Отменен предыдущий NetworkCallback")
            } catch (e: Exception) {
                Log.w(TAG, "Не удалось отменить предыдущий callback: ${e.message}")
            }
            networkCallback = null
        }
        
        // Проверяем доступность Ethernet среди всех сетей
        if (!isEthernetAvailable()) {
            val error = "Ethernet (LAN) недоступен"
            Log.w(TAG, "⚠️ $error")
            onFailure(error)
            return
        }
        
        // Создаем NetworkRequest для Ethernet
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
            .build()
        
        // Создаем НОВЫЙ callback для отслеживания состояния сети
        val newCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                Log.d(TAG, "✅ Ethernet network доступен")
                ethernetNetwork = network
                
                // КРИТИЧНО: Привязываем процесс к Ethernet
                val bound = connectivityManager.bindProcessToNetwork(network)
                if (bound) {
                    Log.d(TAG, "✅ Процесс привязан к Ethernet. Все соединения теперь через LAN!")
                    onSuccess()
                } else {
                    Log.e(TAG, "❌ Не удалось привязать процесс к Ethernet")
                    onFailure("Не удалось привязать процесс к Ethernet")
                }
            }
            
            override fun onLost(network: Network) {
                Log.w(TAG, "⚠️ Ethernet подключение потеряно!")
                // Автоматически вернемся на WiFi (fallback)
                connectivityManager.bindProcessToNetwork(null)
            }
            
            override fun onUnavailable() {
                Log.e(TAG, "❌ Ethernet недоступен после запроса")
                onFailure("Ethernet недоступен")
            }
        }
        
        // Сохраняем новый callback ПЕРЕД регистрацией
        networkCallback = newCallback
        
        // Запрашиваем Ethernet network
        try {
            connectivityManager.requestNetwork(request, newCallback)
            Log.d(TAG, "📡 NetworkRequest для Ethernet отправлен...")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Ошибка при запросе Ethernet network", e)
            networkCallback = null  // Очищаем при ошибке
            onFailure("Ошибка: ${e.message}")
        }
    }
    
    /**
     * Отменяет привязку к Ethernet и возвращается на автоматический выбор сети
     * (обычно WiFi)
     */
    fun unbindFromLAN() {
        Log.d(TAG, "🔄 Отмена привязки к LAN...")
        
        val connectivityManager = this.connectivityManager
        if (connectivityManager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            // Отменяем привязку процесса
            connectivityManager.bindProcessToNetwork(null)
            Log.d(TAG, "✅ Привязка к LAN отменена. Возврат к автоматическому выбору сети.")
            
            // Отменяем NetworkCallback если был
            networkCallback?.let {
                try {
                    connectivityManager.unregisterNetworkCallback(it)
                    networkCallback = null
                } catch (e: Exception) {
                    Log.w(TAG, "Не удалось отменить callback: ${e.message}")
                }
            }
        }
    }
    
    /**
     * Получает текущий тип активного подключения
     */
    fun getCurrentNetworkType(): String {
        val connectivityManager = this.connectivityManager ?: return "UNKNOWN"
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = connectivityManager.activeNetwork ?: return "NONE"
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return "NONE"
            
            return when {
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WiFi"
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "LAN/Ethernet"
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                else -> "OTHER"
            }
        } else {
            @Suppress("DEPRECATION")
            val networkInfo = connectivityManager.activeNetworkInfo ?: return "NONE"
            @Suppress("DEPRECATION")
            return when (networkInfo.type) {
                ConnectivityManager.TYPE_WIFI -> "WiFi"
                ConnectivityManager.TYPE_ETHERNET -> "LAN/Ethernet"
                ConnectivityManager.TYPE_MOBILE -> "Cellular"
                else -> "OTHER"
            }
        }
    }
    
    /**
     * Очистка ресурсов (вызывать в onDestroy)
     */
    fun cleanup() {
        unbindFromLAN()
    }
    
    companion object {
        private const val TAG = "NetworkSwitcher"
    }
}
