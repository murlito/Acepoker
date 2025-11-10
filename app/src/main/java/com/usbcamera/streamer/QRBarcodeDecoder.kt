package com.usbcamera.streamer

import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.tasks.await

/**
 * Детектор QR-кодов для игральных карт
 * 
 * Использует ML Kit Barcode Scanning для быстрого и надежного распознавания
 * QR-кодов с минимальной задержкой.
 */
class QRBarcodeDecoder {
    
    companion object {
        private const val TAG = "QRBarcodeDecoder"
        
        private val RANKS = arrayOf("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K")
        private val SUITS = arrayOf("S", "H", "D", "C")
        private val SUIT_SYMBOLS = mapOf("S" to "♠", "H" to "♥", "D" to "♦", "C" to "♣")
    }
    
    data class DetectedQRCode(
        val rawValue: String,
        val cardName: String,
        val cornerPoints: Array<android.graphics.Point>
    )
    
    private val scanner = BarcodeScanning.getClient()
    
    /**
     * Синхронное декодирование QR-кодов из изображения
     * 
     * @param bitmap Изображение для сканирования
     * @return Список обнаруженных QR-кодов с названиями карт
     */
    suspend fun detectAndDecode(bitmap: Bitmap): List<DetectedQRCode> {
        try {
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            val barcodes = scanner.process(inputImage).await()
            
            val results = mutableListOf<DetectedQRCode>()
            
            for (barcode in barcodes) {
                // Обрабатываем только QR-коды
                if (barcode.valueType == Barcode.TYPE_TEXT) {
                    val rawValue = barcode.rawValue ?: continue
                    
                    // Декодируем в название карты
                    val cardName = decodeCardName(rawValue)
                    if (cardName != null) {
                        val corners = barcode.cornerPoints?.map { 
                            android.graphics.Point(it.x, it.y) 
                        }?.toTypedArray() ?: emptyArray()
                        
                        results.add(DetectedQRCode(rawValue, cardName, corners))
                        Log.d(TAG, "✅ QR-код распознан: $rawValue → $cardName")
                    } else {
                        Log.d(TAG, "⚠️ QR-код не является картой: $rawValue")
                    }
                }
            }
            
            if (results.isNotEmpty()) {
                Log.d(TAG, "🎴 Найдено карт: ${results.size}")
            }
            
            return results
            
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка сканирования QR-кода: ${e.message}")
            return emptyList()
        }
    }
    
    /**
     * Декодирует строку QR-кода в название карты
     * 
     * @param qrData Данные из QR-кода (например, "AS", "KH")
     * @return Название карты (например, "A♠", "K♥") или null если невалидно
     */
    private fun decodeCardName(qrData: String): String? {
        if (qrData.length < 2) return null
        
        // Разбираем rank и suit
        val rank: String
        val suit: String
        
        if (qrData.length == 3 && qrData.startsWith("10")) {
            rank = "10"
            suit = qrData.substring(2)
        } else if (qrData.length == 2) {
            rank = qrData.substring(0, 1)
            suit = qrData.substring(1)
        } else {
            return null
        }
        
        // Проверяем валидность
        if (!RANKS.contains(rank)) return null
        if (!SUITS.contains(suit)) return null
        
        // Формируем название с символом масти
        val suitSymbol = SUIT_SYMBOLS[suit] ?: return null
        return "$rank$suitSymbol"
    }
    
    /**
     * Освобождает ресурсы
     */
    fun release() {
        scanner.close()
    }
}
