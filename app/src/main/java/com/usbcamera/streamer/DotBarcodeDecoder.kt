package com.usbcamera.streamer

import android.graphics.Bitmap
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.*

/**
 * Детектор КРУГЛЫХ "QR-кодов" с ТОЧКАМИ
 * 
 * Распознает круглые коды с 12 точками:
 * - Внешнее кольцо: 6 точек
 * - Среднее кольцо: 4 точки
 * - Внутреннее: 2 точки
 * 
 * Черная точка = 1, Белая точка = 0
 * Работает при любом повороте!
 */
class DotBarcodeDecoder {
    
    companion object {
        private const val TAG = "DotBarcodeDecoder"
        
        // Секретный ключ шифрования
        private const val SECRET_KEY = 45
        
        // Карты
        private val RANKS = arrayOf("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K")
        private val SUITS = arrayOf("S", "H", "D", "C")
        private val SUIT_SYMBOLS = mapOf("S" to "♠", "H" to "♥", "D" to "♦", "C" to "♣")
        
        // Позиции точек (радиус в %, угол в градусах)
        // 0° = ВВЕРХ (где квадрат), углы по часовой стрелке
        private val DOT_POSITIONS = arrayOf(
            // Внешнее кольцо (радиус 78% от общего)
            Pair(0.78, 0.0),    // Бит 0 - вверху (где квадрат)
            Pair(0.78, 60.0),   // Бит 1
            Pair(0.78, 120.0),  // Бит 2
            Pair(0.78, 180.0),  // Бит 3
            Pair(0.78, 240.0),  // Бит 4
            Pair(0.78, 300.0),  // Бит 5
            
            // Среднее кольцо (радиус 50%)
            Pair(0.50, 45.0),   // Бит 6
            Pair(0.50, 135.0),  // Бит 7
            Pair(0.50, 225.0),  // Бит 8
            Pair(0.50, 315.0),  // Бит 9
            
            // Внутреннее кольцо (радиус 25%)
            Pair(0.25, 90.0),   // Бит 10
            Pair(0.25, 270.0)   // Бит 11
        )
        
        // Параметры детекции
        private const val MIN_CIRCLE_SIZE = 0.005  // Минимум 0.5% площади
        private const val MAX_CIRCLE_SIZE = 0.25   // Максимум 25% площади
        private const val CIRCULARITY_THRESHOLD = 0.6  // Круглость
        
        // Параметры метки ориентации (черный квадрат вверху)
        // Квадрат теперь 40×40px (было 24×24px) - лучшая видимость!
        private const val MARKER_MIN_SIZE = 10  // Минимальный размер квадрата
        private const val MARKER_MAX_SIZE = 70  // Максимальный размер квадрата
        private const val MARKER_SQUARENESS = 0.5  // Насколько похож на квадрат (0-1)
    }
    
    /**
     * Детектирует и декодирует круглые коды на изображении
     */
    fun detectAndDecode(bitmap: Bitmap): List<DetectedBarcode> {
        val mat = Mat()
        Utils.bitmapToMat(bitmap, mat)
        
        val results = mutableListOf<DetectedBarcode>()
        
        try {
            // Конвертируем в grayscale
            val gray = Mat()
            Imgproc.cvtColor(mat, gray, Imgproc.COLOR_RGB2GRAY)
            
            // Применяем Gaussian blur
            Imgproc.GaussianBlur(gray, gray, Size(5.0, 5.0), 0.0)
            
            // Бинаризация (адаптивный порог)
            val binary = Mat()
            Imgproc.adaptiveThreshold(
                gray, binary, 255.0,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY_INV,
                11, 2.0
            )
            
            // Находим контуры
            val contours = ArrayList<MatOfPoint>()
            val hierarchy = Mat()
            Imgproc.findContours(
                binary,
                contours,
                hierarchy,
                Imgproc.RETR_EXTERNAL,
                Imgproc.CHAIN_APPROX_SIMPLE
            )
            
            val imageArea = mat.rows() * mat.cols()
            
            // Фильтруем круглые контуры
            for (contour in contours) {
                val area = Imgproc.contourArea(contour)
                
                // Фильтр по размеру
                if (area < imageArea * MIN_CIRCLE_SIZE || area > imageArea * MAX_CIRCLE_SIZE) {
                    continue
                }
                
                // Проверка круглости
                val perimeter = Imgproc.arcLength(MatOfPoint2f(*contour.toArray()), true)
                val circularity = 4 * PI * area / (perimeter * perimeter)
                
                if (circularity < CIRCULARITY_THRESHOLD) {
                    continue
                }
                
                // Находим центр и радиус
                val moments = Imgproc.moments(contour)
                val centerX = (moments.m10 / moments.m00).toInt()
                val centerY = (moments.m01 / moments.m00).toInt()
                val radius = sqrt(area / PI).toInt()
                
                // Пытаемся декодировать
                val decodeResult = decodeCircle(gray, centerX, centerY, radius)
                
                if (decodeResult != null) {
                    val (cardName, cardId) = decodeResult
                    results.add(DetectedBarcode(
                        center = Point(centerX.toDouble(), centerY.toDouble()),
                        radius = radius.toDouble(),
                        cardName = cardName,
                        cardId = cardId
                    ))
                    Log.d(TAG, "✅ Найден код: $cardName в ($centerX, $centerY), R=$radius")
                }
            }
            
            gray.release()
            binary.release()
            hierarchy.release()
            
        } finally {
            mat.release()
        }
        
        return results
    }
    
    /**
     * Находит черный квадрат (метку ориентации) внутри круга
     * @return угол в градусах (0° = вверх) или null
     */
    private fun findOrientationMarker(gray: Mat, centerX: Int, centerY: Int, radius: Int): Double? {
        try {
            // Создаем ROI вокруг круга
            val roiSize = (radius * 2.2).toInt()
            val roiX = (centerX - roiSize / 2).coerceAtLeast(0)
            val roiY = (centerY - roiSize / 2).coerceAtLeast(0)
            val roiWidth = roiSize.coerceAtMost(gray.cols() - roiX)
            val roiHeight = roiSize.coerceAtMost(gray.rows() - roiY)
            
            if (roiWidth <= 0 || roiHeight <= 0) return null
            
            val roi = gray.submat(roiY, roiY + roiHeight, roiX, roiX + roiWidth)
            val roiCenterX = centerX - roiX
            val roiCenterY = centerY - roiY
            
            // Бинаризация
            val binary = Mat()
            Imgproc.threshold(roi, binary, 100.0, 255.0, Imgproc.THRESH_BINARY_INV)
            
            // Находим контуры
            val contours = ArrayList<MatOfPoint>()
            val hierarchy = Mat()
            Imgproc.findContours(binary, contours, hierarchy, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
            
            // Ищем квадрат
            var bestMarker: Point? = null
            var bestDistance = Double.MAX_VALUE
            
            for (contour in contours) {
                val area = Imgproc.contourArea(contour)
                val rect = Imgproc.boundingRect(contour)
                
                // Фильтр по размеру
                if (rect.width < MARKER_MIN_SIZE || rect.width > MARKER_MAX_SIZE) continue
                if (rect.height < MARKER_MIN_SIZE || rect.height > MARKER_MAX_SIZE) continue
                
                // Проверка на квадратность
                val aspectRatio = rect.width.toDouble() / rect.height.toDouble()
                if (aspectRatio < MARKER_SQUARENESS || aspectRatio > 1.0 / MARKER_SQUARENESS) continue
                
                // Центр квадрата
                val markerCenterX = rect.x + rect.width / 2.0
                val markerCenterY = rect.y + rect.height / 2.0
                
                // Расстояние от центра круга
                val dx = markerCenterX - roiCenterX
                val dy = markerCenterY - roiCenterY
                val distFromCenter = sqrt(dx * dx + dy * dy)
                
                // Квадрат должен быть близко к краю круга (ослаблено для лучшей детекции)
                if (distFromCenter < radius * 0.60 || distFromCenter > radius * 1.15) continue
                
                // Выбираем ближайший к ожидаемой позиции
                if (distFromCenter < bestDistance) {
                    bestDistance = distFromCenter
                    bestMarker = Point(markerCenterX, markerCenterY)
                }
            }
            
            roi.release()
            binary.release()
            hierarchy.release()
            
            if (bestMarker != null) {
                // Вычисляем угол от центра к квадрату
                val dx = bestMarker.x - roiCenterX
                val dy = bestMarker.y - roiCenterY
                var angle = Math.toDegrees(atan2(dy, dx))
                
                // Корректируем: atan2 дает 0° = вправо, нам нужно 0° = вверх
                angle = (angle + 90) % 360
                if (angle < 0) angle += 360
                
                Log.d(TAG, "✅ Найден квадрат ориентации: угол=$angle°")
                return angle
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка поиска квадрата: ${e.message}")
        }
        
        return null
    }
    
    /**
     * Декодирует круглый код по центру, радиусу и углу ориентации
     * СТРОГИЙ РЕЖИМ: распознает ТОЛЬКО если найден квадрат ориентации!
     * @return Pair(cardName, cardId) или null
     */
    private fun decodeCircle(gray: Mat, centerX: Int, centerY: Int, radius: Int): Pair<String, Int>? {
        try {
            // Находим квадрат ориентации
            val orientationAngle = findOrientationMarker(gray, centerX, centerY, radius)
            
            if (orientationAngle == null) {
                // ❌ СТРОГИЙ РЕЖИМ: без квадрата - не распознаем!
                // Это предотвращает ложные распознавания
                Log.d(TAG, "❌ Квадрат ориентации не найден - код пропущен")
                return null
            }
            
            // ✅ Квадрат найден - декодируем с точным углом!
            Log.d(TAG, "✅ Квадрат найден, декодирование с углом $orientationAngle°")
            return decodeWithAngle(gray, centerX, centerY, radius, orientationAngle)
            
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка декодирования: ${e.message}")
        }
        
        return null
    }
    
    /**
     * Декодирует код с заданным углом ориентации
     * СТРОГАЯ ВАЛИДАЦИЯ: проверяет наличие всех 12 точек!
     */
    private fun decodeWithAngle(gray: Mat, centerX: Int, centerY: Int, radius: Int, rotationAngle: Double): Pair<String, Int>? {
        try {
            val bits = IntArray(12)
            var dotsFound = 0  // Счетчик найденных точек
            val dotConfidence = mutableListOf<Double>()  // Уверенность в каждой точке
            
            for (i in 0 until 12) {
                val (radiusRatio, angleDeg) = DOT_POSITIONS[i]
                
                // Вычисляем координаты точки С УЧЕТОМ ПОВОРОТА КОДА
                // ВАЖНО: DOT_POSITIONS использует 0°=вверх, но cos/sin работают с 0°=вправо
                // Поэтому нужно вычесть 90° перед конвертацией в радианы
                val totalAngle = angleDeg + rotationAngle - 90.0
                val angleRad = Math.toRadians(totalAngle)
                val dotRadius = radius * radiusRatio
                val x = (centerX + dotRadius * cos(angleRad)).toInt()
                val y = (centerY + dotRadius * sin(angleRad)).toInt()
                
                // Проверяем границы
                if (x < 0 || x >= gray.cols() || y < 0 || y >= gray.rows()) {
                    Log.d(TAG, "❌ Точка $i вне границ изображения")
                    return null
                }
                
                // Читаем яркость в точке (усредняем 7x7 область для надежности)
                var totalBrightness = 0
                var pixelCount = 0
                for (dx in -3..3) {
                    for (dy in -3..3) {
                        val sx = x + dx
                        val sy = y + dy
                        if (sx >= 0 && sx < gray.cols() && sy >= 0 && sy < gray.rows()) {
                            totalBrightness += gray.get(sy, sx)[0].toInt()
                            pixelCount++
                        }
                    }
                }
                
                if (pixelCount < 20) {
                    // Недостаточно пикселей для анализа
                    Log.d(TAG, "❌ Точка $i: недостаточно пикселей ($pixelCount)")
                    return null
                }
                
                val avgBrightness = totalBrightness / pixelCount
                
                // Вычисляем "уверенность" - насколько четко точка черная или белая
                // 0-50: очень черная, 205-255: очень белая, 100-150: серая (плохо!)
                val confidence = if (avgBrightness < 128) {
                    // Черная точка - чем темнее, тем лучше
                    (128 - avgBrightness) / 128.0
                } else {
                    // Белая точка - чем светлее, тем лучше
                    (avgBrightness - 128) / 127.0
                }
                
                dotConfidence.add(confidence)
                
                // СТРОГАЯ ПРОВЕРКА: точка должна быть четко черной или белой (confidence > 0.3)
                if (confidence < 0.3) {
                    Log.d(TAG, "❌ Точка $i размыта: яркость=$avgBrightness, уверенность=${"%.2f".format(confidence)}")
                    return null
                }
                
                // Черная точка (темная) = 1, Белая точка (светлая) = 0
                bits[i] = if (avgBrightness > 128) 0 else 1
                dotsFound++
            }
            
            // ВАЛИДАЦИЯ: все 12 точек должны быть найдены четко
            if (dotsFound != 12) {
                Log.d(TAG, "❌ Найдено только $dotsFound/12 точек")
                return null
            }
            
            // Средняя уверенность
            val avgConfidence = dotConfidence.average()
            Log.d(TAG, "✅ Все 12 точек найдены! Средняя уверенность: ${"%.2f".format(avgConfidence)}")
            
            // Проверяем маркер (первые 3 бита = 111)
            if (bits[0] != 1 || bits[1] != 1 || bits[2] != 1) {
                return null
            }
            
            // Извлекаем зашифрованный ID (биты 3-8)
            var encryptedId = 0
            for (i in 3..8) {
                encryptedId = (encryptedId shl 1) or bits[i]
            }
            
            // Извлекаем контрольную сумму (биты 9-11)
            var checksum = 0
            for (i in 9..11) {
                checksum = (checksum shl 1) or bits[i]
            }
            
            // Проверяем контрольную сумму
            val expectedChecksum = Integer.bitCount(encryptedId) % 8
            if (checksum != expectedChecksum) {
                return null
            }
            
            // Расшифровываем ID
            val cardId = encryptedId xor SECRET_KEY
            
            // Проверяем диапазон (0-51)
            if (cardId < 0 || cardId > 51) {
                return null
            }
            
            // Конвертируем в название карты
            val suitIdx = cardId / 13
            val rankIdx = cardId % 13
            val rank = RANKS[rankIdx]
            val suit = SUITS[suitIdx]
            val symbol = SUIT_SYMBOLS[suit] ?: suit
            
            return Pair("$rank$symbol", cardId)
            
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка декодирования с углом: ${e.message}")
        }
        
        return null
    }
    
    /**
     * Результат детекции (совместимость с RingBarcodeDecoder)
     */
    data class DetectedBarcode(
        val center: Point,
        val radius: Double,
        val cardName: String,
        val cardId: Int
    )
}
