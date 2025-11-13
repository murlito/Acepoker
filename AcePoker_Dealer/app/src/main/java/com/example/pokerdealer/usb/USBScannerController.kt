package com.example.pokerdealer.usb

import android.content.Context
import android.graphics.Bitmap
import android.hardware.usb.UsbDevice
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.example.pokerdealer.engine.CardDetectorHelper
import com.example.pokerdealer.game.GCard
import com.example.pokerdealer.ui.YuvToRgbConverter
import com.herohan.uvcapp.CameraHelper
import com.herohan.uvcapp.ICameraHelper
import com.serenegiant.usb.IFrameCallback
import java.nio.ByteBuffer

/**
 * USB Camera Scanner Controller
 * Uses UVCCamera library to access external USB cameras ONLY (not built-in cameras)
 * Integrates with ML Kit QR code scanner for card detection
 */
class USBScannerController(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val textureView: TextureView,
    private val listener: Listener
) {
    
    interface Listener {
        fun onCardsDetected(cards: List<GCard>)
        fun onCardScanned(card: GCard, totalScanned: Int)  // Промежуточный callback для каждой карты
        fun onCameraReady()  // Камера реально включилась и готова к сканированию
        fun onError(error: String)
    }
    
    private var cameraHelper: ICameraHelper? = null
    private var cardDetectorHelper: CardDetectorHelper? = null
    private var yuvToRgbConverter: YuvToRgbConverter? = null
    
    private var stableFrameCounter = 0
    private var lastDetectedCards: List<String>? = null
    private var isResultSent = false
    private var isProcessing = false
    private var frameSkipCounter = 0
    
    private var currentDevice: UsbDevice? = null
    private var currentWidth = 640
    private var currentHeight = 480
    private var currentSurface: Surface? = null
    private var frameCounter = 0
    
    // Dynamic card count requirement (Flop=3, Turn=1, River=1)
    private var requiredCardCount = 2  // Default for players
    private var scanTimeoutMs: Long = 30000  // 30 seconds timeout
    
    // Frame callback for QR scanning
    private val frameCallback = IFrameCallback { frame ->
        // Skip every other frame for performance
        frameSkipCounter++
        if (frameSkipCounter % 2 != 0) {
            return@IFrameCallback
        }
        
        if (isProcessing || isResultSent) {
            return@IFrameCallback
        }
        
        frameCounter++
        if (frameCounter % 30 == 0) {  // Every ~3 seconds
            Log.d(TAG, "📹 Кадры приходят ($frameCounter frames)")
        }
        
        try {
            isProcessing = true
            
            // Convert NV21 ByteBuffer to Bitmap using RenderScript (efficient)
            val bitmap = frame?.let { 
                yuvToRgbConverter?.toBitmap(it, currentWidth, currentHeight)
            }
            
            if (bitmap != null) {
                // Process with QR scanner
                cardDetectorHelper?.detect(bitmap, 0)
                bitmap.recycle() // Free bitmap memory
            } else {
                if (frameCounter == 5) {  // Log once
                    Log.e(TAG, "❌ Bitmap конвертация не удалась!")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error processing frame", e)
        } finally {
            isProcessing = false
        }
    }
    
    // Camera state callback
    private val stateCallback = object : ICameraHelper.StateCallback {
        override fun onAttach(device: UsbDevice) {
            Log.d(TAG, "📷 USB Camera attached: ${device.productName}")
            currentDevice = device
            cameraHelper?.selectDevice(device)
        }
        
        override fun onDeviceOpen(device: UsbDevice, isFirstOpen: Boolean) {
            Log.d(TAG, "📷 USB Camera permission granted")
            currentDevice = device  // Сохраняем для переоткрытия
            cameraHelper?.openCamera()
        }
        
        override fun onCameraOpen(device: UsbDevice) {
            Log.d(TAG, "📷 USB Camera opened successfully")
            
            // Start preview
            cameraHelper?.startPreview()
            
            // Get preview size
            cameraHelper?.previewSize?.let { size ->
                currentWidth = size.width
                currentHeight = size.height
                Log.d(TAG, "📐 Preview size: ${currentWidth}x${currentHeight}")
                
                // Adjust TextureView aspect ratio
                textureView.post {
                    val aspectRatio = currentWidth.toFloat() / currentHeight.toFloat()
                    val params = textureView.layoutParams
                    params.height = (textureView.width / aspectRatio).toInt()
                    textureView.layoutParams = params
                }
            }
            
            // Create and store surface reference (fix surface leak)
            if (currentSurface == null) {
                currentSurface = textureView.surfaceTexture?.let { Surface(it) }
            }
            currentSurface?.let { cameraHelper?.addSurface(it, false) }
            
            // Set frame callback for QR scanning (using NV21 format for Android compatibility)
            cameraHelper?.setFrameCallback(frameCallback, com.serenegiant.usb.UVCCamera.PIXEL_FORMAT_NV21)
            
            Log.d(TAG, "✅ USB Camera ready for scanning")
            
            // ВАЖНО! Уведомляем MainActivity что камера РЕАЛЬНО готова
            listener.onCameraReady()
        }
        
        override fun onCameraClose(device: UsbDevice) {
            Log.d(TAG, "📷 USB Camera closed")
            
            // Remove surface
            currentSurface?.let { cameraHelper?.removeSurface(it) }
        }
        
        override fun onDeviceClose(device: UsbDevice) {
            Log.d(TAG, "📷 USB Device closed")
        }
        
        override fun onDetach(device: UsbDevice) {
            Log.d(TAG, "📷 USB Camera detached")
            currentDevice = null
            
            // Surface error to user
            listener.onError("USB камера отключена. Подключите камеру и начните новую раздачу.")
        }
        
        override fun onCancel(device: UsbDevice) {
            Log.d(TAG, "⚠️ USB Camera permission denied")
            listener.onError("Разрешение USB камеры отклонено")
        }
    }
    
    // Card detection listener
    private val detectorListener = object : CardDetectorHelper.DetectorListener {
        override fun onError(error: String) {
            listener.onError(error)
        }
        
        override fun onResults(results: List<GCard>, imageWidth: Int, imageHeight: Int) {
            if (isResultSent) return
            
            val currentCards = results.map { it.short().uppercase() }.sorted()
            
            // Callback для промежуточного состояния (1 карта отсканирована)
            if (currentCards.size == 1 && lastDetectedCards != currentCards) {
                Log.d(TAG, "📷 Отсканирована 1 карта: ${currentCards[0]}")
                listener.onCardScanned(results[0], 1)
                lastDetectedCards = currentCards
                stableFrameCounter = 0
            }
            
            // Финальная проверка (N карт отсканированы)
            if (currentCards.size == requiredCardCount) {
                if (currentCards == lastDetectedCards) {
                    stableFrameCounter++
                } else {
                    stableFrameCounter = 1
                    lastDetectedCards = currentCards
                    
                    // Callback для последней карты
                    Log.d(TAG, "📷 Отсканирована карта ${currentCards.size}/$requiredCardCount: ${currentCards.last()}")
                    listener.onCardScanned(results[currentCards.size - 1], currentCards.size)
                }
                
                if (stableFrameCounter >= STABLE_FRAMES_REQUIRED) {
                    isResultSent = true
                    Log.d(TAG, "✅ Обнаружено ${results.size} стабильных карт: $currentCards")
                    listener.onCardsDetected(results.take(requiredCardCount))
                }
            } else if (currentCards.size > requiredCardCount) {
                // Больше N карт - сбрасываем
                stableFrameCounter = 0
                lastDetectedCards = null
            }
        }
    }
    
    init {
        // Lifecycle observer
        lifecycleOwner.lifecycle.addObserver(LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_DESTROY -> shutdown()
                else -> {}
            }
        })
        
        // TextureView surface listener
        textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surface: android.graphics.SurfaceTexture, width: Int, height: Int) {
                // Create surface only once
                if (currentSurface == null) {
                    currentSurface = Surface(surface)
                }
                currentSurface?.let { cameraHelper?.addSurface(it, false) }
            }
            
            override fun onSurfaceTextureSizeChanged(surface: android.graphics.SurfaceTexture, width: Int, height: Int) {}
            
            override fun onSurfaceTextureDestroyed(surface: android.graphics.SurfaceTexture): Boolean {
                currentSurface?.let { cameraHelper?.removeSurface(it) }
                currentSurface?.release()
                currentSurface = null
                return true
            }
            
            override fun onSurfaceTextureUpdated(surface: android.graphics.SurfaceTexture) {}
        }
    }
    
    fun startScan(cardCount: Int, timeoutMs: Long = 30000) {
        requiredCardCount = cardCount
        scanTimeoutMs = timeoutMs
        Log.d(TAG, "🎯 Запуск сканирования: $cardCount карт, timeout ${timeoutMs}ms")
        start()
    }
    
    fun start() {
        // Создаём CameraHelper только ОДИН РАЗ!
        if (cameraHelper == null) {
            cameraHelper = CameraHelper()
            cameraHelper?.setStateCallback(stateCallback)
            Log.d(TAG, "🎬 CameraHelper создан впервые")
        }
        
        if (cardDetectorHelper == null) {
            cardDetectorHelper = CardDetectorHelper(context, detectorListener)
        }
        
        if (yuvToRgbConverter == null) {
            yuvToRgbConverter = YuvToRgbConverter(context)
        }
        
        // КРИТИЧНО! Берём СВЕЖИЙ device из deviceList вместо stale currentDevice!
        val deviceList = cameraHelper?.deviceList
        if (deviceList != null && deviceList.isNotEmpty()) {
            val freshDevice = deviceList[0]
            Log.d(TAG, "🎬 Переоткрываем камеру (свежий device): ${freshDevice.productName}")
            
            // Явно вызываем selectDevice для СВЕЖЕГО device
            cameraHelper?.selectDevice(freshDevice)
        } else if (currentDevice != null) {
            // Fallback на кешированный device (только для первого запуска)
            Log.d(TAG, "⚠️ deviceList пустой, пробуем кешированный device: ${currentDevice?.productName}")
            cameraHelper?.selectDevice(currentDevice)
        } else {
            Log.d(TAG, "🎬 Ждём первое подключение камеры (onAttach)...")
        }
    }
    
    fun stopPreview() {
        cameraHelper?.stopPreview()
        cameraHelper?.closeCamera()
        
        // Очищаем stale device чтобы start() брал свежий из deviceList
        currentDevice = null
        
        Log.d(TAG, "📷 USB Camera preview остановлен, device очищен")
    }
    
    fun reset() {
        stableFrameCounter = 0
        lastDetectedCards = null
        isResultSent = false
        isProcessing = false
        frameSkipCounter = 0
        frameCounter = 0
        Log.d(TAG, "🔄 USB Scanner сброшен")
    }
    
    fun shutdown() {
        // Release surface
        currentSurface?.let { cameraHelper?.removeSurface(it) }
        currentSurface?.release()
        currentSurface = null
        
        cameraHelper?.release()
        cameraHelper = null
        
        cardDetectorHelper?.clear()
        cardDetectorHelper = null
        
        yuvToRgbConverter = null
        
        Log.d(TAG, "🛑 USB Scanner выключен")
    }
    
    companion object {
        private const val TAG = "USBScannerController"
        private const val STABLE_FRAMES_REQUIRED = 2  // Уменьшено с 5 до 2 для быстрого подтверждения
    }
}
