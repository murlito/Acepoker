package com.usbcamera.streamer

import android.content.Context
import android.graphics.Rect
import android.util.Log
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.abs

class CardDetector(context: Context? = null) {
    
    companion object {
        private const val TAG = "CardDetector"
        private const val CARD_ASPECT_RATIO = 0.71 // 63.5mm / 88.9mm for poker cards
        private const val ASPECT_RATIO_TOLERANCE = 0.25
        private const val MIN_CARD_AREA = 2000.0
        private const val MAX_CARD_AREA = 300000.0
        private const val MIN_MATCH_SCORE = 0.50
    }
    
    private var templates: List<CardTemplate> = emptyList()
    
    init {
        if (context != null) {
            templates = CardTemplate.loadTemplatesFromAssets(context)
            Log.d(TAG, "Initialized with ${templates.size} card templates")
        } else {
            Log.d(TAG, "Initialized without templates (context not provided)")
        }
    }
    
    data class DetectedCard(
        val bounds: Rect,
        val confidence: Float,
        val cardName: String? = null,
        val matchScore: Float = 0f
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
            Imgproc.Canny(blurred, edges, 30.0, 100.0)
            
            val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0))
            Imgproc.dilate(edges, edges, kernel)
            
            val contours = ArrayList<MatOfPoint>()
            val hierarchy = Mat()
            Imgproc.findContours(edges, contours, hierarchy, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
            
            Log.d(TAG, "Found ${contours.size} contours")
            
            val detectedCards = mutableListOf<DetectedCard>()
            
            for (contour in contours) {
                val area = Imgproc.contourArea(contour)
                
                if (area < MIN_CARD_AREA || area > MAX_CARD_AREA) {
                    continue
                }
                
                val approx = MatOfPoint2f()
                val contour2f = MatOfPoint2f(*contour.toArray())
                val peri = Imgproc.arcLength(contour2f, true)
                Imgproc.approxPolyDP(contour2f, approx, 0.02 * peri, true)
                
                if (approx.rows() == 4) {
                    val boundRect = Imgproc.boundingRect(contour)
                    
                    val aspectRatio = boundRect.width.toFloat() / boundRect.height.toFloat()
                    
                    Log.d(TAG, "4-corner shape: area=$area, aspectRatio=$aspectRatio, size=${boundRect.width}x${boundRect.height}")
                    
                    val verticalCard = abs(aspectRatio - CARD_ASPECT_RATIO) < ASPECT_RATIO_TOLERANCE
                    val horizontalCard = abs(aspectRatio - (1 / CARD_ASPECT_RATIO)) < ASPECT_RATIO_TOLERANCE
                    
                    if (verticalCard || horizontalCard) {
                        val targetRatio = if (verticalCard) CARD_ASPECT_RATIO else (1 / CARD_ASPECT_RATIO)
                        val confidence = 1.0f - (abs(aspectRatio - targetRatio) / ASPECT_RATIO_TOLERANCE).toFloat()
                        
                        val roi = gray.submat(boundRect)
                        val (cardName, matchScore) = if (templates.isNotEmpty()) {
                            matchCardTemplate(roi)
                        } else {
                            Pair(null, 0f)
                        }
                        roi.release()
                        
                        detectedCards.add(
                            DetectedCard(
                                bounds = Rect(
                                    boundRect.x,
                                    boundRect.y,
                                    boundRect.x + boundRect.width,
                                    boundRect.y + boundRect.height
                                ),
                                confidence = confidence.coerceIn(0f, 1f),
                                cardName = cardName,
                                matchScore = matchScore
                            )
                        )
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
                Log.d(TAG, "✅ Detected ${detectedCards.size} cards!")
                detectedCards.forEach { card ->
                    if (card.cardName != null) {
                        Log.d(TAG, "   🎴 ${card.cardName} (match: ${(card.matchScore * 100).toInt()}%)")
                    }
                }
            }
            return detectedCards
            
        } catch (e: Exception) {
            Log.e(TAG, "Error detecting cards", e)
            return emptyList()
        }
    }
    
    private fun matchCardTemplate(cardRoi: Mat): Pair<String?, Float> {
        if (templates.isEmpty()) {
            return Pair(null, 0f)
        }
        
        val resized = Mat()
        try {
            Imgproc.resize(cardRoi, resized, Size(100.0, 140.0))
            
            var bestMatch: String? = null
            var bestScore = 0.0
            
            for (template in templates) {
                val result = Mat()
                try {
                    Imgproc.matchTemplate(resized, template.template, result, Imgproc.TM_CCOEFF_NORMED)
                    
                    val minMaxResult = Core.minMaxLoc(result)
                    val score = minMaxResult.maxVal
                    
                    if (score > bestScore) {
                        bestScore = score
                        bestMatch = template.name
                    }
                } finally {
                    result.release()
                }
            }
            
            Log.d(TAG, "🔍 Best match: $bestMatch with score ${(bestScore * 100).toInt()}% (threshold: ${(MIN_MATCH_SCORE * 100).toInt()}%, templates: ${templates.size})")
            
            return if (bestScore >= MIN_MATCH_SCORE) {
                Pair(bestMatch, bestScore.toFloat())
            } else {
                Pair(null, 0f)
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Error matching template", e)
            return Pair(null, 0f)
        } finally {
            resized.release()
        }
    }
    
    fun release() {
        templates.forEach { it.release() }
        templates = emptyList()
    }
}
