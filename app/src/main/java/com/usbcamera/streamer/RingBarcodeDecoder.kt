package com.usbcamera.streamer

import android.graphics.Bitmap
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.cos
import kotlin.math.sin

/**
 * Детектор круглых штрих-кодов с КОНЦЕНТРИЧЕСКИМИ КОЛЬЦАМИ
 * 
 * Новая система:
 * - 12 концентрических колец = 12 бит
 * - Толстое кольцо = 1, Тонкое = 0
 * - Не зависит от ротации!
 * - Проще и надежнее детекция
 * 
 * Структура:
 * - Маркер (3 бита): 111
 * - ID (6 бит): зашифрованный XOR с SECRET_KEY
 * - Чексумма (3 бита): количество единиц в ID % 8
 */
class RingBarcodeDecoder {
    
    companion object {
        private const val TAG = "RingBarcodeDecoder"
        
        // Константы детекции
        private const val MIN_AREA_PERCENT = 0.005  // Минимальный размер 0.5%
        private const val MIN_CIRCULARITY = 0.6     // Минимальная круглость
        
        // Константы декодирования
        private const val NUM_RINGS = 12            // Количество колец
        private const val SECRET_KEY = 45           // Секретный ключ
        private const val CENTER_RADIUS_RATIO = 0.22 // Радиус центра (22% от общего)
        private const val BORDER_WIDTH_RATIO = 0.03  // Ширина контура (3% от общего)
        private const val SAMPLE_ANGLES = 8         // Сколько углов семплировать
        private const val SAMPLES_PER_RING = 3      // Сколько точек в каждом кольце
        
        // Названия карт
        private val RANKS = arrayOf("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K")
        private val SUITS = arrayOf("♠", "♥", "♦", "♣")
        private val SUIT_CODES = arrayOf("S", "H", "D", "C")
    }
    
    data class DetectedBarcode(
        val center: Point,
        val radius: Double,
        val cardName: String,
        val cardId: Int
    )
    
    /**
     * Детектирует и декодирует круглые коды на изображении
     */
    fun detectAndDecode(bitmap: Bitmap): List<DetectedBarcode> {
        val mat = Mat()
        val gray = Mat()
        val blurred = Mat()
        val thresh = Mat()
        val hierarchy = Mat()
        val results = mutableListOf<DetectedBarcode>()
        
        try {
            // Конвертируем в OpenCV Mat
            Utils.bitmapToMat(bitmap, mat)
            
            // Оттенки серого
            Imgproc.cvtColor(mat, gray, Imgproc.COLOR_BGR2GRAY)
            
            // Размытие
            Imgproc.GaussianBlur(gray, blurred, Size(5.0, 5.0), 0.0)
            
            // Бинаризация
            Imgproc.threshold(blurred, thresh, 127.0, 255.0, Imgproc.THRESH_BINARY)
            
            // Находим контуры
            val contours = ArrayList<MatOfPoint>()
            Imgproc.findContours(
                thresh, contours, hierarchy,
                Imgproc.RETR_EXTERNAL,
                Imgproc.CHAIN_APPROX_SIMPLE
            )
            
            Log.d(TAG, "🔍 Найдено контуров: ${contours.size}, Размер кадра: ${gray.width()}x${gray.height()}")
            
            val frameArea = gray.width() * gray.height()
            val minArea = frameArea * MIN_AREA_PERCENT
            
            var filteredBySize = 0
            var filteredByCircularity = 0
            var decoded = 0
            
            // Анализируем каждый контур
            for ((index, contour) in contours.withIndex()) {
                val area = Imgproc.contourArea(contour)
                
                // Фильтр по размеру
                if (area < minArea) {
                    filteredBySize++
                    contour.release()
                    continue
                }
                
                // Находим минимальный описывающий круг
                val center = Point()
                val radius = FloatArray(1)
                Imgproc.minEnclosingCircle(MatOfPoint2f(*contour.toArray()), center, radius)
                
                // Проверяем круглость
                val circleArea = Math.PI * radius[0] * radius[0]
                val circularity = area / circleArea
                
                if (circularity < MIN_CIRCULARITY) {
                    filteredByCircularity++
                    contour.release()
                    continue
                }
                
                Log.d(TAG, "   Контур #$index: area=${area.toInt()}, radius=${"%.1f".format(radius[0])}, circularity=${"%.2f".format(circularity)}")
                
                // Пытаемся декодировать
                val cardId = decodeRingBarcode(gray, center, radius[0].toDouble())
                if (cardId != null) {
                    val cardName = idToCard(cardId)
                    results.add(DetectedBarcode(center, radius[0].toDouble(), cardName, cardId))
                    decoded++
                    Log.d(TAG, "🎴✅ Декодирован код: $cardName (ID: $cardId)")
                }
                
                contour.release()
            }
            
            Log.d(TAG, "📊 Статистика: отфильтровано по размеру=$filteredBySize, по круглости=$filteredByCircularity, декодировано=$decoded")
            
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка детекции", e)
        } finally {
            mat.release()
            gray.release()
            blurred.release()
            thresh.release()
            hierarchy.release()
        }
        
        return results
    }
    
    /**
     * Декодирует круглый код с концентрическими кольцами
     */
    private fun decodeRingBarcode(gray: Mat, center: Point, radius: Double): Int? {
        try {
            val centerRadius = radius * CENTER_RADIUS_RATIO
            val availableSpace = radius - centerRadius
            val avgRingWidth = availableSpace / NUM_RINGS
            
            // Измеряем ширину колец с нескольких углов для надежности
            val bitsCollected = mutableListOf<List<Int>>()
            
            for (angleIdx in 0 until SAMPLE_ANGLES) {
                val angle = angleIdx * (2 * Math.PI / SAMPLE_ANGLES)
                val bits = measureRingsAtAngle(gray, center, centerRadius, avgRingWidth, angle)
                
                if (bits != null && bits.size == NUM_RINGS) {
                    bitsCollected.add(bits)
                }
            }
            
            if (bitsCollected.isEmpty()) {
                return null
            }
            
            // Усредняем биты со всех углов (большинством голосов)
            val finalBits = mutableListOf<Int>()
            for (ringIdx in 0 until NUM_RINGS) {
                val votes = bitsCollected.map { it[ringIdx] }
                val ones = votes.count { it == 1 }
                val bit = if (ones > votes.size / 2) 1 else 0
                finalBits.add(bit)
            }
            
            Log.d(TAG, "📖 Прочитанные биты (${finalBits.size}): ${finalBits.joinToString("")}")
            
            // Декодируем биты
            return decodeBits(finalBits)
            
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка декодирования", e)
            return null
        }
    }
    
    /**
     * Измеряет ширину колец под определенным углом
     * Кольца идут от КРАЯ к ЦЕНТРУ (как нарисовано в генераторе)
     */
    private fun measureRingsAtAngle(
        gray: Mat,
        center: Point,
        centerRadius: Double,
        avgRingWidth: Double,
        angle: Double
    ): List<Int>? {
        val bits = mutableListOf<Int>()
        
        // Начинаем от края (радиус минус контур)
        val outerRadius = centerRadius / CENTER_RADIUS_RATIO  // Восстанавливаем полный радиус
        val borderWidth = outerRadius * BORDER_WIDTH_RATIO
        var currentRadius = outerRadius - borderWidth
        
        // Читаем кольца от края к центру (в обратном порядке, как генератор рисует)
        for (ringIdx in NUM_RINGS - 1 downTo 0) {
            // Семплируем несколько точек в этом кольце
            val samples = mutableListOf<Double>()
            
            for (sampleIdx in 0 until SAMPLES_PER_RING) {
                // Читаем точки внутри кольца
                val offset = -avgRingWidth / 2 + (sampleIdx * avgRingWidth / SAMPLES_PER_RING)
                val r = currentRadius + offset
                val x = (center.x + r * cos(angle)).toInt()
                val y = (center.y + r * sin(angle)).toInt()
                
                // Проверяем границы
                if (x < 0 || y < 0 || x >= gray.width() || y >= gray.height()) {
                    return null
                }
                
                val brightness = gray.get(y, x)[0]
                samples.add(brightness)
            }
            
            // Определяем толщину кольца по яркости
            val avgBrightness = samples.average()
            
            // Толстое кольцо (14px) = больше черных пикселей = меньше яркость = 1
            // Тонкое кольцо (8px) = меньше черных пикселей = больше яркость = 0
            val bit = if (avgBrightness < 128) 1 else 0
            bits.add(bit)
            
            // Переходим к следующему кольцу (ближе к центру)
            currentRadius -= avgRingWidth
        }
        
        // Биты получились в обратном порядке (от последнего к первому)
        // Разворачиваем их обратно
        return bits.reversed()
    }
    
    /**
     * Декодирует битовый массив в ID карты
     */
    private fun decodeBits(bits: List<Int>): Int? {
        if (bits.size != NUM_RINGS) return null
        
        // Проверяем маркер начала (111)
        if (bits[0] != 1 || bits[1] != 1 || bits[2] != 1) {
            Log.w(TAG, "Неверный маркер: ${bits.take(3).joinToString("")}")
            return null
        }
        
        // Читаем зашифрованный ID (6 бит)
        var encryptedId = 0
        for (i in 3..8) {
            encryptedId = (encryptedId shl 1) or bits[i]
        }
        
        // Читаем контрольную сумму (3 бита)
        var checksum = 0
        for (i in 9..11) {
            checksum = (checksum shl 1) or bits[i]
        }
        
        // Расшифровываем ID
        val cardId = encryptedId xor SECRET_KEY
        
        // Проверяем контрольную сумму
        val expectedChecksum = Integer.bitCount(encryptedId) % 8
        if (checksum != expectedChecksum) {
            Log.w(TAG, "Неверная чексумма: получено $checksum, ожидалось $expectedChecksum")
            return null
        }
        
        // Проверяем диапазон
        if (cardId !in 0..51) {
            Log.w(TAG, "ID вне диапазона: $cardId")
            return null
        }
        
        Log.d(TAG, "✅ Декодирован: ${idToCard(cardId)} (ID: $cardId, Encrypted: $encryptedId, Checksum: $checksum)")
        return cardId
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
