package com.usbcamera.streamer

import android.graphics.Bitmap
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.*

/**
 * Детектор ЦВЕТНЫХ круглых кодов с 4 ЦВЕТАМИ
 * 
 * НОВАЯ СИСТЕМА:
 * - 6 точек вместо 12
 * - 4 цвета: Черный, Красный, Синий, Зеленый
 * - Каждая точка = 2 бита
 * - В 2 РАЗА БЫСТРЕЕ!
 * 
 * HSV детекция для точного определения цвета
 */
class ColorBarcodeDecoder {
    
    companion object {
        private const val TAG = "ColorBarcodeDecoder"
        
        private const val SECRET_KEY = 45
        
        private val RANKS = arrayOf("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K")
        private val SUITS = arrayOf("S", "H", "D", "C")
        private val SUIT_SYMBOLS = mapOf("S" to "♠", "H" to "♥", "D" to "♦", "C" to "♣")
        
        // 6 точек (радиус в %, угол в градусах)
        private val DOT_POSITIONS = arrayOf(
            // Внешнее кольцо (4 точки, радиус 78%)
            Pair(0.78, 0.0),    // Точка 0: биты 0-1
            Pair(0.78, 90.0),   // Точка 1: биты 2-3
            Pair(0.78, 180.0),  // Точка 2: биты 4-5
            Pair(0.78, 270.0),  // Точка 3: биты 6-7
            
            // Внутреннее кольцо (2 точки, радиус 39%)
            Pair(0.39, 45.0),   // Точка 4: биты 8-9
            Pair(0.39, 225.0)   // Точка 5: биты 10-11
        )
        
        private const val MIN_CIRCLE_SIZE = 0.005
        private const val MAX_CIRCLE_SIZE = 0.25
        private const val CIRCULARITY_THRESHOLD = 0.40  // Понижен до 0.40 (было 0.7→0.55→0.40)
        
        private const val MARKER_MIN_SIZE = 10
        private const val MARKER_MAX_SIZE = 70
        private const val MARKER_SQUARENESS = 0.5
        
        // HSV диапазоны для цветов
        // H: 0-180 (OpenCV использует H/2), S: 0-255, V: 0-255
        
        // Черный: V очень низкое
        private val BLACK_V_MAX = 50
        
        // Красный: H близко к 0 или 180
        private val RED_H_LOW1 = 0
        private val RED_H_HIGH1 = 10
        private val RED_H_LOW2 = 170
        private val RED_H_HIGH2 = 180
        private val RED_S_MIN = 100
        private val RED_V_MIN = 100
        
        // Синий: H ~110-130
        private val BLUE_H_LOW = 100
        private val BLUE_H_HIGH = 130
        private val BLUE_S_MIN = 100
        private val BLUE_V_MIN = 100
        
        // Зеленый: H ~40-80
        private val GREEN_H_LOW = 40
        private val GREEN_H_HIGH = 80
        private val GREEN_S_MIN = 100
        private val GREEN_V_MIN = 100
    }
    
    data class DetectedBarcode(
        val center: Point,
        val radius: Double,
        val cardName: String,
        val cardId: Int
    )
    
    fun detectAndDecode(bitmap: Bitmap): List<DetectedBarcode> {
        val mat = Mat()
        Utils.bitmapToMat(bitmap, mat)
        
        val results = mutableListOf<DetectedBarcode>()
        
        try {
            Log.d(TAG, "🎬 detectAndDecode ВЫЗВАН! Bitmap: ${bitmap.width}x${bitmap.height}, CIRCULARITY_THRESHOLD=$CIRCULARITY_THRESHOLD")
            
            val gray = Mat()
            Imgproc.cvtColor(mat, gray, Imgproc.COLOR_RGB2GRAY)
            Imgproc.GaussianBlur(gray, gray, Size(5.0, 5.0), 0.0)
            
            // HSV для детекции цветов
            val hsv = Mat()
            Imgproc.cvtColor(mat, hsv, Imgproc.COLOR_RGB2HSV)
            
            val binary = Mat()
            Imgproc.adaptiveThreshold(
                gray, binary, 255.0,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY_INV,
                21, 4.0
            )
            
            val contours = ArrayList<MatOfPoint>()
            val hierarchy = Mat()
            Imgproc.findContours(binary, contours, hierarchy, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
            
            Log.d(TAG, "🔍 Найдено контуров: ${contours.size}")
            
            val imageArea = mat.rows() * mat.cols()
            
            for (contour in contours) {
                val area = Imgproc.contourArea(contour)
                
                if (area < imageArea * MIN_CIRCLE_SIZE || area > imageArea * MAX_CIRCLE_SIZE) {
                    continue
                }
                
                // Проверка на ЧЕРНЫЙ контур
                if (!hasBlackOutline(gray, contour)) {
                    Log.d(TAG, "❌ Контур отклонен: нет черного контура (area=$area)")
                    continue
                }
                
                val perimeter = Imgproc.arcLength(MatOfPoint2f(*contour.toArray()), true)
                val circularity = 4 * PI * area / (perimeter * perimeter)
                
                if (circularity < CIRCULARITY_THRESHOLD) {
                    Log.d(TAG, "❌ Контур отклонен: не круглый (circularity=$circularity)")
                    continue
                }
                
                val moments = Imgproc.moments(contour)
                val centerX = (moments.m10 / moments.m00).toInt()
                val centerY = (moments.m01 / moments.m00).toInt()
                val radius = sqrt(area / PI).toInt()
                
                Log.d(TAG, "🔍 Кандидат: центр=($centerX,$centerY), R=$radius, area=$area")
                
                // Декодируем с HSV
                val decodeResult = decodeCircle(hsv, gray, centerX, centerY, radius)
                
                if (decodeResult != null) {
                    val (cardName, cardId) = decodeResult
                    results.add(DetectedBarcode(
                        center = Point(centerX.toDouble(), centerY.toDouble()),
                        radius = radius.toDouble(),
                        cardName = cardName,
                        cardId = cardId
                    ))
                    Log.d(TAG, "✅ РАСПОЗНАНО: $cardName в ($centerX, $centerY), R=$radius")
                } else {
                    Log.d(TAG, "❌ Не декодировано: центр=($centerX,$centerY)")
                }
            }
            
            gray.release()
            hsv.release()
            binary.release()
            hierarchy.release()
            
        } finally {
            mat.release()
        }
        
        return results
    }
    
    /**
     * Проверяет наличие ЧЕРНОГО контура у круга
     * Проверяем только узкое кольцо по контуру, а не весь ROI!
     */
    private fun hasBlackOutline(gray: Mat, contour: MatOfPoint): Boolean {
        return try {
            // Находим центр и радиус круга
            val moments = Imgproc.moments(contour)
            if (moments.m00 == 0.0) return false
            
            val centerX = (moments.m10 / moments.m00).toInt()
            val centerY = (moments.m01 / moments.m00).toInt()
            val area = Imgproc.contourArea(contour)
            val radius = sqrt(area / PI).toInt()
            
            // Проверяем 8 точек на контуре круга
            var blackPoints = 0
            val numSamples = 8
            
            for (i in 0 until numSamples) {
                val angle = 2 * PI * i / numSamples
                val x = (centerX + radius * cos(angle)).toInt()
                val y = (centerY + radius * sin(angle)).toInt()
                
                // Проверяем границы
                if (x < 0 || x >= gray.cols() || y < 0 || y >= gray.rows()) continue
                
                // Читаем яркость в точке контура (3x3 область)
                var totalBrightness = 0
                var count = 0
                for (dx in -1..1) {
                    for (dy in -1..1) {
                        val sx = x + dx
                        val sy = y + dy
                        if (sx >= 0 && sx < gray.cols() && sy >= 0 && sy < gray.rows()) {
                            totalBrightness += gray.get(sy, sx)[0].toInt()
                            count++
                        }
                    }
                }
                
                if (count > 0) {
                    val avgBrightness = totalBrightness / count
                    // Если точка темная (< 120) = черный контур (повышен порог)
                    if (avgBrightness < 120) {
                        blackPoints++
                    }
                }
            }
            
            // Минимум 3 из 8 точек должны быть черными (смягчено с 5)
            blackPoints >= 3
            
        } catch (e: Exception) {
            false
        }
    }
    
    /**
     * Декодирует круг с цветными точками
     */
    private fun decodeCircle(hsv: Mat, gray: Mat, centerX: Int, centerY: Int, radius: Int): Pair<String, Int>? {
        try {
            // 1. Находим черный квадрат (ориентация)
            val orientationAngle = findOrientationMarker(gray, centerX, centerY, radius)
            
            if (orientationAngle == null) {
                Log.d(TAG, "❌ Черный квадрат НЕ НАЙДЕН!")
                return null
            }
            
            Log.d(TAG, "✅ Черный квадрат найден, угол=$orientationAngle°")
            
            // 2. Декодируем с учетом ориентации
            return decodeWithAngle(hsv, centerX, centerY, radius, orientationAngle)
            
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка декодирования: ${e.message}")
        }
        
        return null
    }
    
    /**
     * Находит черный квадрат (метку ориентации)
     */
    private fun findOrientationMarker(gray: Mat, centerX: Int, centerY: Int, radius: Int): Double? {
        try {
            val roiSize = (radius * 2.2).toInt()
            val roiX = (centerX - roiSize / 2).coerceAtLeast(0)
            val roiY = (centerY - roiSize / 2).coerceAtLeast(0)
            val roiWidth = roiSize.coerceAtMost(gray.cols() - roiX)
            val roiHeight = roiSize.coerceAtMost(gray.rows() - roiY)
            
            if (roiWidth <= 0 || roiHeight <= 0) return null
            
            val roi = gray.submat(roiY, roiY + roiHeight, roiX, roiX + roiWidth)
            val roiCenterX = centerX - roiX
            val roiCenterY = centerY - roiY
            
            val binary = Mat()
            // Threshold повышен до 130 для лучшей детекции при слабом контрасте
            Imgproc.threshold(roi, binary, 130.0, 255.0, Imgproc.THRESH_BINARY_INV)
            
            val contours = ArrayList<MatOfPoint>()
            val hierarchy = Mat()
            Imgproc.findContours(binary, contours, hierarchy, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
            
            Log.d(TAG, "🔎 Поиск квадрата: найдено ${contours.size} контуров в ROI")
            
            var bestMarker: Point? = null
            var bestDistance = Double.MAX_VALUE
            var candidatesCount = 0
            
            for (contour in contours) {
                val rect = Imgproc.boundingRect(contour)
                
                if (rect.width < MARKER_MIN_SIZE || rect.width > MARKER_MAX_SIZE) {
                    Log.d(TAG, "  ⚠️ Квадрат отклонен: размер ${rect.width}x${rect.height} (лимит: $MARKER_MIN_SIZE-$MARKER_MAX_SIZE)")
                    continue
                }
                if (rect.height < MARKER_MIN_SIZE || rect.height > MARKER_MAX_SIZE) {
                    Log.d(TAG, "  ⚠️ Квадрат отклонен: размер ${rect.width}x${rect.height} (лимит: $MARKER_MIN_SIZE-$MARKER_MAX_SIZE)")
                    continue
                }
                
                val aspectRatio = rect.width.toDouble() / rect.height.toDouble()
                if (aspectRatio < MARKER_SQUARENESS || aspectRatio > 1.0 / MARKER_SQUARENESS) {
                    Log.d(TAG, "  ⚠️ Квадрат отклонен: aspect ratio=$aspectRatio (лимит: $MARKER_SQUARENESS-${1.0/MARKER_SQUARENESS})")
                    continue
                }
                
                candidatesCount++
                
                val markerCenterX = rect.x + rect.width / 2.0
                val markerCenterY = rect.y + rect.height / 2.0
                
                val dx = markerCenterX - roiCenterX
                val dy = markerCenterY - roiCenterY
                val distFromCenter = sqrt(dx * dx + dy * dy)
                
                if (distFromCenter < radius * 0.60 || distFromCenter > radius * 1.15) {
                    Log.d(TAG, "  ⚠️ Квадрат отклонен: расстояние=$distFromCenter, radius=$radius (лимит: ${radius*0.60}-${radius*1.15})")
                    continue
                }
                
                if (distFromCenter < bestDistance) {
                    bestDistance = distFromCenter
                    bestMarker = Point(markerCenterX, markerCenterY)
                }
            }
            
            roi.release()
            binary.release()
            hierarchy.release()
            
            Log.d(TAG, "🔎 Кандидатов квадратов: $candidatesCount")
            
            if (bestMarker != null) {
                val dx = bestMarker.x - roiCenterX
                val dy = bestMarker.y - roiCenterY
                var angle = Math.toDegrees(atan2(dy, dx))
                
                angle = (angle + 90) % 360
                if (angle < 0) angle += 360
                
                Log.d(TAG, "✅ Квадрат найден на расстоянии $bestDistance, угол=$angle°")
                return angle
            } else {
                Log.d(TAG, "❌ Ни один квадрат не подошел по критериям")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка поиска квадрата: ${e.message}")
        }
        
        return null
    }
    
    /**
     * Декодирует с заданным углом ориентации
     * Читает 6 ЦВЕТНЫХ точек через HSV
     */
    private fun decodeWithAngle(hsv: Mat, centerX: Int, centerY: Int, radius: Int, rotationAngle: Double): Pair<String, Int>? {
        try {
            val colors = IntArray(6)
            val colorNames = arrayOf("Черн", "Красн", "Син", "Зелен")
            
            for (i in 0 until 6) {
                val (radiusRatio, angleDeg) = DOT_POSITIONS[i]
                
                val totalAngle = angleDeg + rotationAngle - 90.0
                val angleRad = Math.toRadians(totalAngle)
                val dotRadius = radius * radiusRatio
                val x = (centerX + dotRadius * cos(angleRad)).toInt()
                val y = (centerY + dotRadius * sin(angleRad)).toInt()
                
                if (x < 0 || x >= hsv.cols() || y < 0 || y >= hsv.rows()) {
                    Log.d(TAG, "❌ Точка $i вне границ: ($x,$y)")
                    return null
                }
                
                // Определяем цвет через HSV (область 7x7)
                val color = detectColorHSV(hsv, x, y)
                
                if (color == -1) {
                    Log.d(TAG, "❌ Точка $i: цвет НЕ ОПРЕДЕЛЕН в ($x,$y)")
                    return null
                }
                
                colors[i] = color
                Log.d(TAG, "✓ Точка $i: ${colorNames[color]} ($color)")
            }
            
            Log.d(TAG, "📋 Все цвета: ${colors.joinToString()}")
            
            // Преобразуем 6 цветов в 12 бит
            val bits = IntArray(12)
            for (i in 0 until 6) {
                bits[i * 2] = (colors[i] shr 1) and 1
                bits[i * 2 + 1] = colors[i] and 1
            }
            
            // Проверяем маркер (биты 0-1 должны быть 11)
            if (bits[0] != 1 || bits[1] != 1) {
                Log.d(TAG, "❌ Неверный маркер: биты[0-1]=${bits[0]}${bits[1]} (должно быть 11)")
                return null
            }
            
            // Извлекаем ID (биты 2-7)
            var encryptedId = 0
            for (i in 2..7) {
                encryptedId = (encryptedId shl 1) or bits[i]
            }
            
            // Контрольная сумма (биты 8-11)
            var checksum = 0
            for (i in 8..11) {
                checksum = (checksum shl 1) or bits[i]
            }
            
            val expectedChecksum = Integer.bitCount(encryptedId) % 16
            if (checksum != expectedChecksum) {
                Log.d(TAG, "❌ Контрольная сумма: $checksum != $expectedChecksum")
                return null
            }
            
            // Расшифровываем
            val cardId = encryptedId xor SECRET_KEY
            
            if (cardId < 0 || cardId > 51) {
                Log.d(TAG, "❌ Неверный ID карты: $cardId")
                return null
            }
            
            val suitIdx = cardId / 13
            val rankIdx = cardId % 13
            val rank = RANKS[rankIdx]
            val suit = SUITS[suitIdx]
            val suitSymbol = SUIT_SYMBOLS[suit] ?: suit
            val cardName = "$rank$suitSymbol"
            
            return Pair(cardName, cardId)
            
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка декодирования с углом: ${e.message}")
            return null
        }
    }
    
    /**
     * Определяет цвет точки по HSV
     * Возвращает: 0=Черный, 1=Красный, 2=Синий, 3=Зеленый, -1=Неизвестно
     * 
     * ВАЖНО: Hue циклический (0° = 180° = красный), поэтому считаем пиксели в диапазонах!
     */
    private fun detectColorHSV(hsv: Mat, x: Int, y: Int): Int {
        try {
            var blackCount = 0
            var redCount = 0
            var blueCount = 0
            var greenCount = 0
            var totalCount = 0
            
            // Анализируем область 7x7, считаем пиксели каждого цвета
            for (dx in -3..3) {
                for (dy in -3..3) {
                    val sx = x + dx
                    val sy = y + dy
                    if (sx >= 0 && sx < hsv.cols() && sy >= 0 && sy < hsv.rows()) {
                        val pixel = hsv.get(sy, sx)
                        val h = pixel[0]
                        val s = pixel[1]
                        val v = pixel[2]
                        
                        totalCount++
                        
                        // Черный: V очень низкое
                        if (v < BLACK_V_MAX) {
                            blackCount++
                        }
                        // Красный: H близко к 0 или 180 (два диапазона!)
                        else if (((h >= RED_H_LOW1 && h <= RED_H_HIGH1) || 
                                 (h >= RED_H_LOW2 && h <= RED_H_HIGH2)) && 
                                 s >= RED_S_MIN && v >= RED_V_MIN) {
                            redCount++
                        }
                        // Синий: H ~110-130
                        else if (h >= BLUE_H_LOW && h <= BLUE_H_HIGH && 
                                 s >= BLUE_S_MIN && v >= BLUE_V_MIN) {
                            blueCount++
                        }
                        // Зеленый: H ~40-80
                        else if (h >= GREEN_H_LOW && h <= GREEN_H_HIGH && 
                                 s >= GREEN_S_MIN && v >= GREEN_V_MIN) {
                            greenCount++
                        }
                    }
                }
            }
            
            if (totalCount < 20) return -1
            
            // Находим доминирующий цвет (минимум 40% пикселей)
            val threshold = totalCount * 0.4
            
            // Проверяем в порядке приоритета
            if (blackCount >= threshold) return 0
            if (greenCount >= threshold) return 3
            if (blueCount >= threshold) return 2
            if (redCount >= threshold) return 1
            
            return -1
            
        } catch (e: Exception) {
            return -1
        }
    }
}
