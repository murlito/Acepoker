package com.example.acepoker.ui

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.acepoker.engine.CardDetectorHelper
import com.example.acepoker.game.GCard
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class ScannerController(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val previewView: PreviewView,
    private val listener: Listener
) {
    
    interface Listener {
        fun onCardsDetected(cards: List<GCard>)
        fun onError(error: String)
    }
    
    private var cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private var cardDetectorHelper: CardDetectorHelper? = null
    private var yuvToRgbConverter: YuvToRgbConverter? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var imageAnalyzer: ImageAnalysis? = null
    
    private var stableFrameCounter = 0
    private var lastDetectedCards: List<String>? = null
    private var isResultSent = false
    
    private val detectorListener = object : CardDetectorHelper.DetectorListener {
        override fun onError(error: String) {
            listener.onError(error)
        }
        
        override fun onResults(results: List<GCard>, imageWidth: Int, imageHeight: Int) {
            if (isResultSent) return
            
            val currentCards = results.map { it.short().uppercase() }.sorted()
            
            if (currentCards.size == REQUIRED_CARD_COUNT) {
                if (currentCards == lastDetectedCards) {
                    stableFrameCounter++
                } else {
                    stableFrameCounter = 1
                    lastDetectedCards = currentCards
                }
                
                if (stableFrameCounter >= STABLE_FRAMES_REQUIRED) {
                    isResultSent = true
                    Log.d(TAG, "✅ Обнаружено ${results.size} стабильных карт: $currentCards")
                    listener.onCardsDetected(results.take(2))
                }
            } else {
                stableFrameCounter = 0
                lastDetectedCards = null
            }
        }
    }
    
    fun start() {
        if (cardDetectorHelper == null) {
            cardDetectorHelper = CardDetectorHelper(context, detectorListener)
            yuvToRgbConverter = YuvToRgbConverter(context)
        }
        
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                cameraProvider = cameraProviderFuture.get()
                bindCamera()
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка инициализации камеры", e)
                listener.onError("Не удалось запустить камеру")
            }
        }, ContextCompat.getMainExecutor(context))
    }
    
    private fun bindCamera() {
        val provider = cameraProvider ?: return
        
        val preview = Preview.Builder().build().also {
            it.setSurfaceProvider(previewView.surfaceProvider)
        }
        
        val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        
        imageAnalyzer = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .also {
                it.setAnalyzer(cameraExecutor, ::detectCards)
            }
        
        try {
            provider.unbindAll()
            provider.bindToLifecycle(
                lifecycleOwner,
                cameraSelector,
                preview,
                imageAnalyzer
            )
            Log.d(TAG, "📷 Камера запущена")
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка привязки камеры", e)
            listener.onError("Ошибка камеры: ${e.message}")
        }
    }
    
    @SuppressLint("UnsafeOptInUsageError")
    private fun detectCards(imageProxy: ImageProxy) {
        val bitmap = imageProxy.image?.let { yuvToRgbConverter?.toBitmap(it) }
        
        if (bitmap != null) {
            cardDetectorHelper?.detect(bitmap, imageProxy.imageInfo.rotationDegrees)
        }
        
        imageProxy.close()
    }
    
    fun stopPreview() {
        cameraProvider?.unbindAll()
        Log.d(TAG, "📷 Камера остановлена")
    }
    
    fun reset() {
        stableFrameCounter = 0
        lastDetectedCards = null
        isResultSent = false
        Log.d(TAG, "🔄 Сканер сброшен")
    }
    
    fun shutdown() {
        stopPreview()
        cardDetectorHelper?.clear()
        cardDetectorHelper = null
        yuvToRgbConverter = null
        cameraExecutor.shutdown()
        Log.d(TAG, "🛑 Сканер выключен")
    }
    
    companion object {
        private const val TAG = "ScannerController"
        private const val REQUIRED_CARD_COUNT = 2
        private const val STABLE_FRAMES_REQUIRED = 5
    }
}
