package com.example.acepoker.scanner

import android.graphics.Bitmap
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage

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
    
    data class DetectedBarcode(
        val center: android.graphics.Point,
        val radius: Double,
        val cardName: String,
        val rawValue: String,
        val cardId: Int
    )
    
    private val options = BarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
        .build()
    
    private val scanner = BarcodeScanning.getClient(options)
    
    /**
     * Синхронное декодирование QR-кодов из изображения
     * Возвращает список в совместимом формате с ColorBarcodeDecoder
     * 
     * @param bitmap Изображение для сканирования
     * @param rotationDegrees Угол поворота изображения (0, 90, 180, 270)
     * @return Список обнаруженных QR-кодов с названиями карт
     */
    fun detectAndDecode(bitmap: Bitmap, rotationDegrees: Int = 0): List<DetectedBarcode> {
        try {
            val inputImage = InputImage.fromBitmap(bitmap, rotationDegrees)
            
            // Синхронно ждем результат
            val barcodes = Tasks.await(scanner.process(inputImage))
            
            val results = mutableListOf<DetectedBarcode>()
            
            for (barcode in barcodes) {
                // Обрабатываем только QR-коды и текстовые коды
                if (barcode.valueType == Barcode.TYPE_TEXT || barcode.valueType == Barcode.TYPE_URL) {
                    val rawValue = barcode.rawValue ?: continue
                    
                    // Декодируем в название карты
                    val cardName = decodeCardName(rawValue)
                    if (cardName != null) {
                        // Вычисляем центр и радиус из bounding box
                        val boundingBox = barcode.boundingBox
                        val center = if (boundingBox != null) {
                            android.graphics.Point(
                                boundingBox.centerX(),
                                boundingBox.centerY()
                            )
                        } else {
                            android.graphics.Point(0, 0)
                        }
                        
                        val radius = if (boundingBox != null) {
                            (boundingBox.width() + boundingBox.height()) / 4.0
                        } else {
                            0.0
                        }
                        
                        // Генерируем ID карты (0-51)
                        val cardId = calculateCardId(rawValue)
                        
                        results.add(DetectedBarcode(center, radius, cardName, rawValue, cardId))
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
            Log.e(TAG, "Ошибка сканирования QR-кода: ${e.message}", e)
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
     * Вычисляет числовой ID карты (0-51)
     */
    private fun calculateCardId(qrData: String): Int {
        val rank: String
        val suit: String
        
        if (qrData.length == 3 && qrData.startsWith("10")) {
            rank = "10"
            suit = qrData.substring(2)
        } else if (qrData.length >= 2) {
            rank = qrData.substring(0, qrData.length - 1)
            suit = qrData.substring(qrData.length - 1)
        } else {
            return 0
        }
        
        val rankIndex = RANKS.indexOf(rank)
        val suitIndex = SUITS.indexOf(suit)
        
        if (rankIndex < 0 || suitIndex < 0) return 0
        
        return suitIndex * 13 + rankIndex
    }
    
    /**
     * Освобождает ресурсы
     */
    fun release() {
        scanner.close()
    }
}
