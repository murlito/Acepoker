package com.example.acepoker.usb

import android.content.Context
import android.graphics.Bitmap
import android.hardware.usb.UsbDevice
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.example.acepoker.engine.CardDetectorHelper
import com.example.acepoker.game.GCard
import com.example.acepoker.ui.YuvToRgbConverter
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
            
            // Финальная проверка (2 карты отсканированы)
            if (currentCards.size == REQUIRED_CARD_COUNT) {
                if (currentCards == lastDetectedCards) {
                    stableFrameCounter++
                } else {
                    stableFrameCounter = 1
                    lastDetectedCards = currentCards
                    
                    // Callback для второй карты
                    Log.d(TAG, "📷 Отсканирована 2 карта: ${currentCards[1]}")
                    listener.onCardScanned(results[1], 2)
                }
                
                if (stableFrameCounter >= STABLE_FRAMES_REQUIRED) {
                    isResultSent = true
                    Log.d(TAG, "✅ Обнаружено ${results.size} стабильных карт: $currentCards")
                    listener.onCardsDetected(results.take(2))
                }
            } else if (currentCards.size > REQUIRED_CARD_COUNT) {
                // Больше 2 карт - сбрасываем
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
    
    fun start() {
        if (cameraHelper == null) {
            cameraHelper = CameraHelper()
            cameraHelper?.setStateCallback(stateCallback)
        }
        
        if (cardDetectorHelper == null) {
            cardDetectorHelper = CardDetectorHelper(context, detectorListener)
        }
        
        if (yuvToRgbConverter == null) {
            yuvToRgbConverter = YuvToRgbConverter(context)
        }
        
        // КРИТИЧНО: Регистрируем USB Monitor ПЕРЕД проверкой deviceList!
        val registered = cameraHelper?.registerUsbMonitor(context.applicationContext)
        Log.d(TAG, "🎬 USB Monitor регистрация: $registered")
        
        // Небольшая задержка чтобы USB monitor успел обработать устройства
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            // ВАЖНО! Проверяем уже подключенные камеры
            val devices = cameraHelper?.deviceList
            Log.d(TAG, "📷 Поиск камер: найдено ${devices?.size ?: 0} устройств")
            
            if (devices != null && devices.isNotEmpty()) {
                val device = devices[0]  // Берём первую камеру
                Log.d(TAG, "📷 Найдена камера: ${device.productName}")
                
                // ВРЕМЕННАЯ ДИАГНОСТИКА - покажем Toast
                listener.onError("DEBUG: Найдена ${device.productName}")
                
                // Проверяем разрешение
                val hasPermission = cameraHelper?.hasPermission(device) ?: false
                Log.d(TAG, "🔐 Разрешение: $hasPermission")
                
                if (hasPermission) {
                    Log.d(TAG, "✅ Разрешение есть - открываем")
                    listener.onError("DEBUG: Разрешение OK, открываем...")
                    cameraHelper?.selectDevice(device)  // → onDeviceOpen → onCameraOpen
                } else {
                    Log.d(TAG, "⚠️ Нет разрешения - запрашиваем")
                    listener.onError("DEBUG: Запрашиваем разрешение...")
                    cameraHelper?.requestPermission(device)
                }
            } else {
                Log.d(TAG, "❌ USB камеры не найдены!")
                listener.onError("DEBUG: deviceList вернул ${devices?.size ?: "null"}!")
            }
        }, 300)  // 300ms задержка
    }
    
    fun stopPreview() {
        cameraHelper?.stopPreview()
        cameraHelper?.closeCamera()
        cameraHelper?.unregisterUsbMonitor()  // Отключаем USB monitor
        Log.d(TAG, "📷 USB Camera preview остановлен")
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
        private const val REQUIRED_CARD_COUNT = 2
        private const val STABLE_FRAMES_REQUIRED = 2  // Уменьшено с 5 до 2 для быстрого подтверждения
    }
}
