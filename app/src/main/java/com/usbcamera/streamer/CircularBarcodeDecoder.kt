package com.usbcamera.streamer

import android.graphics.Bitmap
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.*

/**
 * Декодер круглых штрих-кодов для игральных карт
 * Формат: радиальные сектора с черно-белыми паттернами
 * Только те, кто знает SECRET_KEY, могут их прочитать!
 */
class CircularBarcodeDecoder {
    
    companion object {
        private const val TAG = "CircularBarcodeDecoder"
        
        // Секретный ключ для расшифровки (должен совпадать с генератором!)
        private const val SECRET_KEY = 45  // 0b101101
        
        // Параметры кода (должны совпадать с генератором!)
        private const val NUM_RINGS = 6
        private const val NUM_SECTORS = 8
        
        // Список всех 52 карт
        private val RANKS = arrayOf("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K")
        private val SUITS = arrayOf("♠", "♥", "♦", "♣")  // Spades, Hearts, Diamonds, Clubs
        private val SUIT_CODES = arrayOf("S", "H", "D", "C")
    }
    
    data class DetectedBarcode(
        val center: Point,
        val radius: Double,
        val cardName: String,
        val cardId: Int
    )
    
    /**
     * Детектирует и декодирует круглые штрих-коды на изображении
     */
    fun detectAndDecode(bitmap: Bitmap): List<DetectedBarcode> {
        val mat = Mat()
        val gray = Mat()
        val thresh = Mat()
        
        try {
            Utils.bitmapToMat(bitmap, mat)
            
            // Конвертируем в оттенки серого
            Imgproc.cvtColor(mat, gray, Imgproc.COLOR_BGR2GRAY)
            
            // Бинаризация
            Imgproc.threshold(gray, thresh, 127.0, 255.0, Imgproc.THRESH_BINARY)
            
            // Находим контуры
            val contours = ArrayList<MatOfPoint>()
            val hierarchy = Mat()
            Imgproc.findContours(
                thresh, contours, hierarchy,
                Imgproc.RETR_TREE,
                Imgproc.CHAIN_APPROX_SIMPLE
            )
            
            val results = mutableListOf<DetectedBarcode>()
            
            Log.d(TAG, "🔍 Найдено контуров: ${contours.size}, Размер кадра: ${bitmap.width}x${bitmap.height}")
            
            // Ищем круглые контуры
            var filteredBySize = 0
            var filteredByCircularity = 0
            var filteredByCenter = 0
            var decoded = 0
            
            for (i in contours.indices) {
                val contour = contours[i]
                val area = Imgproc.contourArea(contour)
                
                // Фильтруем по размеру (уменьшаем минимум до 0.5%)
                val minArea = (bitmap.width * bitmap.height * 0.005).toDouble()  // Минимум 0.5% от кадра
                val maxArea = (bitmap.width * bitmap.height * 0.8).toDouble()    // Максимум 80% от кадра
                if (area < minArea || area > maxArea) {
                    filteredBySize++
                    contour.release()
                    continue
                }
                
                // Проверяем круглость
                val contour2f = MatOfPoint2f()
                contour.convertTo(contour2f, org.opencv.core.CvType.CV_32F)
                
                val center = Point()
                val radius = FloatArray(1)
                Imgproc.minEnclosingCircle(contour2f, center, radius)
                contour2f.release()
                
                val circleArea = Math.PI * radius[0] * radius[0]
                val circularity = area / circleArea
                
                Log.d(TAG, "   Контур #$i: area=${"%.0f".format(area)}, radius=${"%.1f".format(radius[0])}, circularity=${"%.2f".format(circularity)}")
                
                if (circularity < 0.6) {  // Снижаем порог с 0.7 до 0.6
                    filteredByCircularity++
                    contour.release()
                    continue
                }
                
                // Проверяем, есть ли черный центр (маркер)
                val hasCenter = hasBlackCenter(gray, center, radius[0].toDouble())
                Log.d(TAG, "   Контур #$i: hasBlackCenter=$hasCenter")
                
                if (!hasCenter) {
                    filteredByCenter++
                    contour.release()
                    continue
                }
                
                // Пытаемся декодировать
                val cardId = decodeBarcode(gray, center, radius[0].toDouble())
                Log.d(TAG, "   Контур #$i: decoded cardId=$cardId")
                
                if (cardId != null && cardId in 0..51) {
                    val cardName = idToCard(cardId)
                    results.add(DetectedBarcode(center, radius[0].toDouble(), cardName, cardId))
                    Log.d(TAG, "🎴✅ Декодирован круглый код: $cardName (ID: $cardId)")
                    decoded++
                }
                
                contour.release()
            }
            
            Log.d(TAG, "📊 Статистика: отфильтровано по размеру=$filteredBySize, по круглости=$filteredByCircularity, по центру=$filteredByCenter, декодировано=$decoded")
            
            hierarchy.release()
            return results
            
        } finally {
            mat.release()
            gray.release()
            thresh.release()
        }
    }
    
    /**
     * Проверяет наличие черного центра (маркер начала)
     */
    private fun hasBlackCenter(gray: Mat, center: Point, radius: Double): Boolean {
        val centerRadius = (radius * 0.15).toInt()  // 15% от общего радиуса
        
        val x = center.x.toInt()
        val y = center.y.toInt()
        
        if (x - centerRadius < 0 || y - centerRadius < 0 ||
            x + centerRadius >= gray.width() || y + centerRadius >= gray.height()) {
            return false
        }
        
        val roi = gray.submat(
            y - centerRadius, y + centerRadius,
            x - centerRadius, x + centerRadius
        )
        
        val mean = Core.mean(roi)
        roi.release()
        
        val brightness = mean.`val`[0]
        Log.d(TAG, "      Яркость центра: ${"%.1f".format(brightness)} (порог < 165)")
        
        // Центр должен быть темным (< 165 для слабой печати)
        return brightness < 165.0
    }
    
    /**
     * Декодирует круглый штрих-код
     */
    private fun decodeBarcode(gray: Mat, center: Point, radius: Double): Int? {
        try {
            val centerRadius = radius * 0.15
            val ringWidth = (radius - centerRadius) / NUM_RINGS
            
            val bits = mutableListOf<Int>()
            
            // Читаем биты по СЕКТОРАМ, а не по кольцам!
            // Это позволяет простым сдвигом поддерживать ротацию
            for (sector in 0 until NUM_SECTORS) {
                // Читаем из середины сектора (как генератор рисует)
                val angleStart = sector * (2 * Math.PI / NUM_SECTORS)
                val angleMid = angleStart + (Math.PI / NUM_SECTORS)
                
                for (ring in 0 until NUM_RINGS) {
                    // Читаем из середины кольца
                    val currentRadius = centerRadius + ring * ringWidth + ringWidth / 2
                    
                    // Координаты точки в этом секторе этого кольца
                    // ВАЖНО: Y идет вниз в изображении, поэтому sin с минусом НЕ нужен
                    val x = (center.x + currentRadius * cos(angleMid)).toInt()
                    val y = (center.y + currentRadius * sin(angleMid)).toInt()
                    
                    // Проверяем границы
                    if (x < 0 || y < 0 || x >= gray.width() || y >= gray.height()) {
                        bits.add(0)  // Заполняем нулём если вышли за границы
                        continue
                    }
                    
                    // Читаем яркость
                    val brightness = gray.get(y, x)[0]
                    
                    // Преобразуем в бит (темный = 1, светлый = 0)
                    val bit = if (brightness < 128) 1 else 0
                    bits.add(bit)
                }
            }
            
            // Декодируем данные
            return decodeBits(bits)
            
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка декодирования", e)
            return null
        }
    }
    
    /**
     * Декодирует битовый массив в ID карты
     */
    private fun decodeBits(bits: List<Int>): Int? {
        if (bits.size < 12) return null
        
        Log.d(TAG, "📖 Прочитанные биты (${bits.size}): ${bits.joinToString("")}")
        Log.d(TAG, "   По секторам:")
        for (sector in 0 until NUM_SECTORS) {
            val start = sector * NUM_RINGS
            val end = start + NUM_RINGS
            Log.d(TAG, "      Сектор $sector: ${bits.subList(start, end).joinToString("")}")
        }
        
        // Пробуем все возможные ротации (поддержка любой ориентации карты!)
        for (rotation in 0 until NUM_SECTORS) {
            // Сдвигаем биты на rotation секторов
            // Так как теперь читаем по секторам, простой сдвиг работает корректно!
            val rotatedBits = mutableListOf<Int>()
            for (i in bits.indices) {
                val sectorShift = rotation * NUM_RINGS
                rotatedBits.add(bits[(i + sectorShift) % bits.size])
            }
            
            Log.d(TAG, "   Ротация $rotation: ${rotatedBits.take(12).joinToString("")} (полные: ${rotatedBits.joinToString("")})")
            
            // Проверяем маркер начала (111)
            if (rotatedBits[0] != 1 || rotatedBits[1] != 1 || rotatedBits[2] != 1) {
                continue
            }
            
            // Читаем зашифрованный ID (6 бит)
            var encryptedId = 0
            for (i in 3..8) {
                encryptedId = (encryptedId shl 1) or rotatedBits[i]
            }
            
            // Читаем контрольную сумму (3 бита)
            var checksum = 0
            for (i in 9..11) {
                checksum = (checksum shl 1) or rotatedBits[i]
            }
            
            // Расшифровываем ID
            val cardId = encryptedId xor SECRET_KEY
            
            // Проверяем контрольную сумму
            val expectedChecksum = Integer.bitCount(encryptedId) % 8
            if (checksum != expectedChecksum) {
                continue
            }
            
            // Проверяем диапазон
            if (cardId !in 0..51) {
                continue
            }
            
            Log.d(TAG, "✅ Декодирован с ротацией $rotation: ${idToCard(cardId)}")
            return cardId
        }
        
        Log.w(TAG, "Не удалось декодировать ни с одной ротацией")
        return null
    }
    
    /**
     * Преобразует ID карты в название (например, "A♠")
     */
    private fun idToCard(cardId: Int): String {
        val suitIdx = cardId / 13
        val rankIdx = cardId % 13
        return "${RANKS[rankIdx]}${SUITS[suitIdx]}"
    }
    
    /**
     * Преобразует ID карты в код (например, "AS")
     */
    fun idToCardCode(cardId: Int): String {
        val suitIdx = cardId / 13
        val rankIdx = cardId % 13
        return "${RANKS[rankIdx]}${SUIT_CODES[suitIdx]}"
    }
}
