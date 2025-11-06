package com.usbcamera.streamer

import android.graphics.Rect
import android.util.Log
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.abs

class CardDetector {
    
    companion object {
        private const val TAG = "CardDetector"
        private const val CARD_ASPECT_RATIO = 0.71f
        private const val ASPECT_RATIO_TOLERANCE = 0.35f
        private const val MIN_CARD_AREA = 1200.0
        private const val MIN_BRIGHTNESS = 180.0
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
            
            val edges = Mat()
            Imgproc.Canny(blurred, edges, 25.0, 75.0)
            
            val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0))
            Imgproc.dilate(edges, edges, kernel)
            
            val contours = ArrayList<MatOfPoint>()
            val hierarchy = Mat()
            Imgproc.findContours(edges, contours, hierarchy, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
            
            val detectedCards = mutableListOf<DetectedCard>()
            
            for (contour in contours) {
                val area = Imgproc.contourArea(contour)
                
                if (area < MIN_CARD_AREA) continue
                
                val approx = MatOfPoint2f()
                val contour2f = MatOfPoint2f(*contour.toArray())
                val peri = Imgproc.arcLength(contour2f, true)
                Imgproc.approxPolyDP(contour2f, approx, 0.04 * peri, true)
                
                if (approx.rows() == 4) {
                    val boundRect = Imgproc.boundingRect(contour)
                    
                    if (boundRect.width < 25 || boundRect.height < 25) {
                        approx.release()
                        contour2f.release()
                        continue
                    }
                    
                    val aspectRatio = boundRect.width.toFloat() / boundRect.height.toFloat()
                    
                    val verticalCard = abs(aspectRatio - CARD_ASPECT_RATIO) < ASPECT_RATIO_TOLERANCE
                    val horizontalCard = abs(aspectRatio - (1f / CARD_ASPECT_RATIO)) < ASPECT_RATIO_TOLERANCE
                    
                    if (verticalCard || horizontalCard) {
                        val roi = gray.submat(boundRect)
                        val meanBrightness = Core.mean(roi).`val`[0]
                        roi.release()
                        
                        val brightnessPercent = (meanBrightness / 255.0 * 100).toInt()
                        Log.d(TAG, "Rect: ratio=${String.format("%.2f", aspectRatio)}, brightness=$brightnessPercent%, size=${boundRect.width}x${boundRect.height}")
                        
                        if (meanBrightness >= MIN_BRIGHTNESS) {
                            val targetRatio = if (verticalCard) CARD_ASPECT_RATIO else (1f / CARD_ASPECT_RATIO)
                            val ratioDiff = abs(aspectRatio - targetRatio)
                            val confidence = (1f - (ratioDiff / ASPECT_RATIO_TOLERANCE)).coerceIn(0f, 1f)
                            
                            detectedCards.add(
                                DetectedCard(
                                    bounds = Rect(
                                        boundRect.x,
                                        boundRect.y,
                                        boundRect.x + boundRect.width,
                                        boundRect.y + boundRect.height
                                    ),
                                    confidence = confidence
                                )
                            )
                            
                            Log.d(TAG, "✅ CARD FOUND! brightness=$brightnessPercent%")
                        } else {
                            Log.d(TAG, "❌ Too dark: $brightnessPercent% (need ≥70%)")
                        }
                    }
                }
                
                approx.release()
                contour2f.release()
            }
            
            mat.release()
            gray.release()
            blurred.release()
            edges.release()
            kernel.release()
            hierarchy.release()
            contours.forEach { it.release() }
            
            if (detectedCards.isNotEmpty()) {
                Log.d(TAG, "🎴 НАЙДЕНО ${detectedCards.size} КАРТ!")
            }
            
            return detectedCards
            
        } catch (e: Exception) {
            Log.e(TAG, "Error detecting cards", e)
            return emptyList()
        }
    }
}
