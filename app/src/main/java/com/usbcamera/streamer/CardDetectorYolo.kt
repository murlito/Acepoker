package com.usbcamera.streamer

import android.content.Context
import android.graphics.Rect
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.min

class CardDetectorYolo(private val context: Context) {
    
    companion object {
        private const val TAG = "CardDetectorYolo"
        private const val MODEL_FILE = "best.tflite"
        private const val LABELS_FILE = "labels.txt"
        private const val INPUT_SIZE = 640
        private const val CONFIDENCE_THRESHOLD = 0.25f
        private const val IOU_THRESHOLD = 0.45f
    }
    
    private var interpreter: Interpreter? = null
    private var labels: List<String> = emptyList()
    private var inputBuffer: ByteBuffer? = null
    
    private var rgbBuffer: IntArray? = null
    private var resizedBuffer: FloatArray? = null
    private var outputBuffer: Array<Array<FloatArray>>? = null
    
    data class DetectedCard(
        val bounds: Rect,
        val confidence: Float,
        val cardName: String
    )
    
    init {
        try {
            Log.d(TAG, "🚀 Starting YOLOv8 initialization...")
            
            // Load labels
            try {
                labels = context.assets.open(LABELS_FILE).bufferedReader().readLines()
                Log.d(TAG, "✅ Loaded ${labels.size} card labels from $LABELS_FILE")
            } catch (e: Exception) {
                Log.e(TAG, "❌ Failed to load labels file: $LABELS_FILE", e)
                Log.e(TAG, "   Make sure labels.txt exists in assets folder")
                throw RuntimeException("Labels file missing or corrupted", e)
            }
            
            // Load model
            val model = try {
                Log.d(TAG, "📂 Loading model from assets: $MODEL_FILE")
                val m = loadModelFile(MODEL_FILE)
                Log.d(TAG, "✅ Model file loaded: $MODEL_FILE (${m.capacity()} bytes)")
                
                // Verify it's a valid TFLite file
                if (m.capacity() < 100) {
                    throw RuntimeException("Model file too small (${m.capacity()} bytes) - possibly corrupted")
                }
                
                m
            } catch (e: Exception) {
                Log.e(TAG, "❌ Failed to load model file: $MODEL_FILE", e)
                Log.e(TAG, "   File size check: trying to read first bytes...")
                throw RuntimeException("Model file loading failed", e)
            }
            
            // Initialize interpreter
            try {
                Log.d(TAG, "🔧 Creating TensorFlow Lite Interpreter...")
                interpreter = Interpreter(model, Interpreter.Options().apply {
                    setNumThreads(4)
                })
                Log.d(TAG, "✅ TensorFlow Lite interpreter created")
                
                val inputShape = interpreter!!.getInputTensor(0).shape()
                val outputShape = interpreter!!.getOutputTensor(0).shape()
                Log.d(TAG, "📊 Model input shape: ${inputShape.contentToString()}")
                Log.d(TAG, "📊 Model output shape: ${outputShape.contentToString()}")
                
            } catch (e: Exception) {
                Log.e(TAG, "❌ Failed to create TensorFlow Lite interpreter", e)
                Log.e(TAG, "   This usually means the .tflite file is corrupted or incompatible")
                Log.e(TAG, "   Model capacity was: ${model.capacity()} bytes")
                throw RuntimeException("TFLite interpreter creation failed", e)
            }
            
            // Allocate input buffer
            inputBuffer = ByteBuffer.allocateDirect(4 * INPUT_SIZE * INPUT_SIZE * 3).apply {
                order(ByteOrder.nativeOrder())
            }
            Log.d(TAG, "✅ Input buffer allocated (${4 * INPUT_SIZE * INPUT_SIZE * 3} bytes)")
            
            // Allocate output buffer (REUSABLE!)
            val outputShape = interpreter!!.getOutputTensor(0).shape()
            outputBuffer = Array(1) { Array(outputShape[1]) { FloatArray(outputShape[2]) } }
            val outputSize = 1 * outputShape[1] * outputShape[2] * 4
            Log.d(TAG, "✅ Output buffer allocated (${outputSize} bytes) - shape: ${outputShape.contentToString()}")
            
            Log.d(TAG, "🎉 YOLOv8 model initialized successfully!")
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ FATAL: Error initializing YOLOv8", e)
            Log.e(TAG, "❌ Stack trace: ${e.stackTraceToString()}")
            interpreter = null
        }
    }
    
    private fun loadModelFile(modelFile: String): MappedByteBuffer {
        val fileDescriptor = context.assets.openFd(modelFile)
        val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        val startOffset = fileDescriptor.startOffset
        val declaredLength = fileDescriptor.declaredLength
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
    }
    
    private var detectionCount = 0
    
    fun detectCards(frameData: ByteArray, width: Int, height: Int): List<DetectedCard> {
        if (interpreter == null) {
            Log.w(TAG, "⚠️ Interpreter not initialized")
            return emptyList()
        }
        
        detectionCount++
        
        try {
            val rgbFrame = yuvToRgbProper(frameData, width, height)
            
            val resizedFrame = resizeFrame(rgbFrame, width, height)
            
            inputBuffer?.rewind()
            for (pixel in resizedFrame) {
                inputBuffer?.putFloat(pixel)
            }
            
            if (detectionCount % 10 == 0) {
                Log.d(TAG, "📊 Detection #$detectionCount")
            }
            
            inputBuffer?.rewind()
            interpreter!!.run(inputBuffer, outputBuffer)
            
            val detections = processYolov8Output(outputBuffer!![0], width, height)
            
            if (detections.isNotEmpty()) {
                Log.d(TAG, "🎴 YOLOv8 detected ${detections.size} cards!")
                detections.forEach { card ->
                    Log.d(TAG, "   📐 ${card.cardName}: ${(card.confidence * 100).toInt()}% at (${card.bounds.left},${card.bounds.top})")
                }
            } else if (detectionCount % 20 == 0) {
                Log.d(TAG, "⚪ No cards detected (check #$detectionCount)")
            }
            
            return detections
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error detecting cards", e)
            return emptyList()
        }
    }
    
    private fun yuvToRgbProper(yuvData: ByteArray, width: Int, height: Int): IntArray {
        val size = width * height
        if (rgbBuffer == null || rgbBuffer!!.size != size) {
            rgbBuffer = IntArray(size)
            Log.d(TAG, "🔄 Allocated RGB buffer: ${size * 4} bytes")
        }
        
        val rgbData = rgbBuffer!!
        val frameSize = width * height
        val uvOffset = frameSize
        
        for (y in 0 until height) {
            for (x in 0 until width) {
                val yIndex = y * width + x
                val uvIndex = uvOffset + (y / 2) * width + (x and 1.inv())
                
                val yValue = (yuvData[yIndex].toInt() and 0xFF) - 16
                val uValue = (yuvData.getOrElse(uvIndex) { 128.toByte() }.toInt() and 0xFF) - 128
                val vValue = (yuvData.getOrElse(uvIndex + 1) { 128.toByte() }.toInt() and 0xFF) - 128
                
                var r = (1.164f * yValue + 1.596f * vValue).toInt()
                var g = (1.164f * yValue - 0.392f * uValue - 0.813f * vValue).toInt()
                var b = (1.164f * yValue + 2.017f * uValue).toInt()
                
                r = r.coerceIn(0, 255)
                g = g.coerceIn(0, 255)
                b = b.coerceIn(0, 255)
                
                rgbData[yIndex] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        
        return rgbData
    }
    
    private fun yuvToRgb(yuvData: ByteArray, width: Int, height: Int): IntArray {
        return yuvToRgbProper(yuvData, width, height)
    }
    
    private fun resizeFrame(frame: IntArray, width: Int, height: Int): FloatArray {
        val size = INPUT_SIZE * INPUT_SIZE * 3
        if (resizedBuffer == null || resizedBuffer!!.size != size) {
            resizedBuffer = FloatArray(size)
            Log.d(TAG, "🔄 Allocated resize buffer: ${size * 4} bytes")
        }
        
        val resized = resizedBuffer!!
        val scaleX = width.toFloat() / INPUT_SIZE
        val scaleY = height.toFloat() / INPUT_SIZE
        
        for (y in 0 until INPUT_SIZE) {
            for (x in 0 until INPUT_SIZE) {
                val srcX = (x * scaleX).toInt().coerceIn(0, width - 1)
                val srcY = (y * scaleY).toInt().coerceIn(0, height - 1)
                
                val pixel = frame[srcY * width + srcX]
                val r = ((pixel shr 16) and 0xFF) / 255.0f
                val g = ((pixel shr 8) and 0xFF) / 255.0f
                val b = (pixel and 0xFF) / 255.0f
                
                val idx = (y * INPUT_SIZE + x) * 3
                resized[idx] = r
                resized[idx + 1] = g
                resized[idx + 2] = b
            }
        }
        
        return resized
    }
    
    private fun processYolov8Output(output: Array<FloatArray>, frameWidth: Int, frameHeight: Int): List<DetectedCard> {
        val detections = mutableListOf<DetectedCard>()
        
        val numFeatures = output.size
        val numDetections = output[0].size
        
        for (i in 0 until numDetections) {
            val x = output[0][i]
            val y = output[1][i]
            val w = output[2][i]
            val h = output[3][i]
            
            var maxScore = 0f
            var classIndex = -1
            
            for (j in 4 until numFeatures) {
                val score = output[j][i]
                if (score > maxScore) {
                    maxScore = score
                    classIndex = j - 4
                }
            }
            
            if (maxScore > CONFIDENCE_THRESHOLD && classIndex >= 0 && classIndex < labels.size) {
                val scaleX = frameWidth.toFloat() / INPUT_SIZE
                val scaleY = frameHeight.toFloat() / INPUT_SIZE
                
                val left = ((x - w / 2) * scaleX).toInt().coerceIn(0, frameWidth)
                val top = ((y - h / 2) * scaleY).toInt().coerceIn(0, frameHeight)
                val right = ((x + w / 2) * scaleX).toInt().coerceIn(0, frameWidth)
                val bottom = ((y + h / 2) * scaleY).toInt().coerceIn(0, frameHeight)
                
                detections.add(
                    DetectedCard(
                        bounds = Rect(left, top, right, bottom),
                        confidence = maxScore,
                        cardName = labels[classIndex]
                    )
                )
            }
        }
        
        return nonMaxSuppression(detections)
    }
    
    private fun nonMaxSuppression(detections: List<DetectedCard>): List<DetectedCard> {
        if (detections.isEmpty()) return emptyList()
        
        val sorted = detections.sortedByDescending { it.confidence }
        val selected = mutableListOf<DetectedCard>()
        
        for (detection in sorted) {
            var shouldSelect = true
            
            for (selectedDetection in selected) {
                val iou = calculateIoU(detection.bounds, selectedDetection.bounds)
                if (iou > IOU_THRESHOLD) {
                    shouldSelect = false
                    break
                }
            }
            
            if (shouldSelect) {
                selected.add(detection)
            }
        }
        
        return selected
    }
    
    private fun calculateIoU(box1: Rect, box2: Rect): Float {
        val intersectionLeft = max(box1.left, box2.left)
        val intersectionTop = max(box1.top, box2.top)
        val intersectionRight = min(box1.right, box2.right)
        val intersectionBottom = min(box1.bottom, box2.bottom)
        
        if (intersectionRight < intersectionLeft || intersectionBottom < intersectionTop) {
            return 0f
        }
        
        val intersectionArea = (intersectionRight - intersectionLeft) * (intersectionBottom - intersectionTop)
        val box1Area = box1.width() * box1.height()
        val box2Area = box2.width() * box2.height()
        val unionArea = box1Area + box2Area - intersectionArea
        
        return intersectionArea.toFloat() / unionArea.toFloat()
    }
    
    fun release() {
        interpreter?.close()
        interpreter = null
        inputBuffer = null
        rgbBuffer = null
        resizedBuffer = null
        outputBuffer = null
        Log.d(TAG, "🧹 YOLOv8 detector released, all buffers cleared")
    }
}
