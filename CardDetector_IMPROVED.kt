package com.usbcamera.streamer

import android.graphics.Rect
import android.util.Log
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.abs

class CardDetector {
    
    companion object {
        private const val TAG = "CardDetector"
        private const val CARD_ASPECT_RATIO = 0.71
        private const val ASPECT_RATIO_TOLERANCE = 0.4
        private const val MIN_CARD_AREA = 1000.0
        private const val MAX_CARD_AREA = 500000.0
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
            Imgproc.adaptiveThreshold(blurred, binary, 255.0, 
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY, 11, 2.0)
            
            val edges = Mat()
            Imgproc.Canny(binary, edges, 20.0, 80.0)
            
            val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0))
            Imgproc.dilate(edges, edges, kernel)
            Imgproc.erode(edges, edges, kernel)
            
            val contours = ArrayList<MatOfPoint>()
            val hierarchy = Mat()
            Imgproc.findContours(edges, contours, hierarchy, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
            
            val detectedCards = mutableListOf<DetectedCard>()
            var rectangleCount = 0
            
            for (contour in contours) {
                val area = Imgproc.contourArea(contour)
                
                if (area < MIN_CARD_AREA || area > MAX_CARD_AREA) {
                    continue
                }
                
                val approx = MatOfPoint2f()
                val contour2f = MatOfPoint2f(*contour.toArray())
                val peri = Imgproc.arcLength(contour2f, true)
                Imgproc.approxPolyDP(contour2f, approx, 0.04 * peri, true)
                
                if (approx.rows() == 4) {
                    rectangleCount++
                    val boundRect = Imgproc.boundingRect(contour)
                    
                    val aspectRatio = boundRect.width.toFloat() / boundRect.height.toFloat()
                    
                    val verticalCard = abs(aspectRatio - CARD_ASPECT_RATIO) < ASPECT_RATIO_TOLERANCE
                    val horizontalCard = abs(aspectRatio - (1 / CARD_ASPECT_RATIO)) < ASPECT_RATIO_TOLERANCE
                    
                    Log.d(TAG, "Rectangle #$rectangleCount: area=${"%.0f".format(area)}, ratio=${"%.2f".format(aspectRatio)}, size=${boundRect.width}x${boundRect.height}, match=${verticalCard || horizontalCard}")
                    
                    if (verticalCard || horizontalCard) {
                        val targetRatio = if (verticalCard) CARD_ASPECT_RATIO else (1 / CARD_ASPECT_RATIO)
                        val confidence = 1.0f - (abs(aspectRatio - targetRatio) / ASPECT_RATIO_TOLERANCE).toFloat()
                        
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
                    }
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
            
            Log.d(TAG, "Total contours: ${contours.size}, Rectangles: $rectangleCount, CARDS FOUND: ${detectedCards.size}")
            
            return detectedCards
            
        } catch (e: Exception) {
            Log.e(TAG, "Error detecting cards", e)
            return emptyList()
        }
    }
}
