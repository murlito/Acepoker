package com.usbcamera.streamer

import android.graphics.Rect
import android.util.Log
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.abs

class CardDetector {
    
    companion object {
        private const val TAG = "CardDetector"
        private const val CARD_ASPECT_RATIO = 0.71 // 63.5mm / 88.9mm for poker cards
        private const val ASPECT_RATIO_TOLERANCE = 0.20 // Только реальные карты!
        private const val MIN_CARD_AREA = 1500.0
        private const val MAX_CARD_AREA = 400000.0
        private const val MIN_CONFIDENCE = 0.50 // Минимум 50% уверенности
    }
    
    data class DetectedCard(
        val bounds: Rect,
        val confidence: Float
    )
    
    fun detectCards(frameData: ByteArray, width: Int, height: Int): List<DetectedCard> {
        try {
            val mat = Mat(height + height / 2, width, CvType.CV_8UC1)
            mat.put(0, 0, frameData)
            
            val gray = Mat()
            Imgproc.cvtColor(mat, gray, Imgproc.COLOR_YUV2GRAY_420)
            
            val blurred = Mat()
            Imgproc.GaussianBlur(gray, blurred, Size(5.0, 5.0), 0.0)
            
            val binary = Mat()
            Imgproc.adaptiveThreshold(
                blurred, binary, 
                255.0, 
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, 
                Imgproc.THRESH_BINARY, 
                11, 
                2.0
            )
            
            val edges = Mat()
            Imgproc.Canny(binary, edges, 20.0, 60.0)
            
            val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0))
            Imgproc.dilate(edges, edges, kernel)
            Imgproc.dilate(edges, edges, kernel)
            
            val contours = ArrayList<MatOfPoint>()
            val hierarchy = Mat()
            Imgproc.findContours(edges, contours, hierarchy, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
            
            Log.d(TAG, "🔍 Frame: ${width}x${height}, Found ${contours.size} contours")
            
            val detectedCards = mutableListOf<DetectedCard>()
            var checkedContours = 0
            var fourCornerShapes = 0
            
            for (contour in contours) {
                val area = Imgproc.contourArea(contour)
                
                if (area < MIN_CARD_AREA || area > MAX_CARD_AREA) {
                    continue
                }
                
                checkedContours++
                
                val approx = MatOfPoint2f()
                val contour2f = MatOfPoint2f(*contour.toArray())
                val peri = Imgproc.arcLength(contour2f, true)
                Imgproc.approxPolyDP(contour2f, approx, 0.03 * peri, true)
                
                val corners = approx.rows()
                
                if (corners >= 3 && corners <= 5) {
                    fourCornerShapes++
                    val boundRect = Imgproc.boundingRect(contour)
                    
                    val screenCoverage = (boundRect.width.toFloat() / width) * (boundRect.height.toFloat() / height)
                    if (screenCoverage > 0.7) {
                        Log.d(TAG, "   ⚠️ Skipped: too large (covers ${(screenCoverage * 100).toInt()}% of screen)")
                        approx.release()
                        contour2f.release()
                        continue
                    }
                    
                    val aspectRatio = boundRect.width.toFloat() / boundRect.height.toFloat()
                    
                    val verticalCard = abs(aspectRatio - CARD_ASPECT_RATIO) < ASPECT_RATIO_TOLERANCE
                    val horizontalCard = abs(aspectRatio - (1 / CARD_ASPECT_RATIO)) < ASPECT_RATIO_TOLERANCE
                    
                    Log.d(TAG, "   📐 $corners-corner: area=${area.toInt()}, ratio=${"%.2f".format(aspectRatio)}, size=${boundRect.width}x${boundRect.height}, vertical=$verticalCard, horizontal=$horizontalCard")
                    
                    if (verticalCard || horizontalCard) {
                        val targetRatio = if (verticalCard) CARD_ASPECT_RATIO else (1 / CARD_ASPECT_RATIO)
                        val confidence = 1.0f - (abs(aspectRatio - targetRatio) / ASPECT_RATIO_TOLERANCE).toFloat()
                        
                        if (confidence >= MIN_CONFIDENCE) {
                            Log.d(TAG, "   ✅ CARD DETECTED! Confidence: ${(confidence * 100).toInt()}%")
                            
                            detectedCards.add(
                                DetectedCard(
                                    bounds = Rect(
                                        boundRect.x,
                                        boundRect.y,
                                        boundRect.x + boundRect.width,
                                        boundRect.y + boundRect.height
                                    ),
                                    confidence = confidence.coerceIn(0f, 1f)
                                )
                            )
                        } else {
                            Log.d(TAG, "   ⚠️ Low confidence: ${(confidence * 100).toInt()}% (need ≥${(MIN_CONFIDENCE * 100).toInt()}%)")
                        }
                    }
                } else if (checkedContours <= 10) {
                    Log.d(TAG, "   ❌ Skipped: area=${area.toInt()}, corners=$corners")
                }
                
                approx.release()
                contour2f.release()
            }
            
            mat.release()
            gray.release()
            blurred.release()
            binary.release()
            edges.release()
            kernel.release()
            hierarchy.release()
            contours.forEach { it.release() }
            
            Log.d(TAG, "📊 Summary: checked=$checkedContours, 3-5corners=$fourCornerShapes, cards=${detectedCards.size}")
            
            if (detectedCards.isNotEmpty()) {
                Log.d(TAG, "🎴 ✅ Detected ${detectedCards.size} cards!")
            }
            return detectedCards
            
        } catch (e: Exception) {
            Log.e(TAG, "Error detecting cards", e)
            return emptyList()
        }
    }
}
