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
    
    private var currentDevice: UsbDevice? = null
    private var currentWidth = 640
    private var currentHeight = 480
    private var currentSurface: Surface? = null
    private var frameCounter = 0
    private var pendingStart = false  // Флаг: камера должна запуститься когда TextureView готов
    
    // КРИТИЧНО: После reset() игнорируем первые кадры чтобы избежать захвата старых карт
    private var resetTimestamp = 0L
    private val RESET_DELAY_MS = 500L  // Игнорируем результаты 500ms после reset()
    
    // НАСТРОЙКА: Угол поворота изображения камеры (0, 90, 180, 270)
    // Попробуйте разные значения если QR коды не распознаются
    var cameraRotation = 90  // ← Измените на 0, 180, 270 если не работает
    
    // Frame callback for QR scanning
    private val frameCallback = IFrameCallback { frame ->
        // Process every frame for better QR detection (no skip)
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
                // Process with QR scanner (используем настраиваемый rotation)
                cardDetectorHelper?.detect(bitmap, cameraRotation)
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
            Log.d(TAG, "   VID: ${device.vendorId}, PID: ${device.productId}")
            // ТОЛЬКО сохраняем device, НЕ вызываем selectDevice!
            // selectDevice будет вызван из start() когда нужно
            currentDevice = device
        }
        
        override fun onDeviceOpen(device: UsbDevice, isFirstOpen: Boolean) {
            Log.d(TAG, "📷 USB Camera permission granted (callback fired)")
            Log.d(TAG, "   Device: ${device.productName}, isFirstOpen=$isFirstOpen")
            currentDevice = device  // Сохраняем для переоткрытия
            Log.d(TAG, "   Opening camera...")
            cameraHelper?.openCamera()
        }
        
        override fun onCameraOpen(device: UsbDevice) {
            Log.d(TAG, "📷 USB Camera opened successfully (callback fired)")
            Log.d(TAG, "   Device: ${device.productName}")
            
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
            
            // Surface уже создан в onSurfaceTextureAvailable, просто используем его
            // НЕ создаём surface здесь - это вызывает дублирование!
            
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
            val currentCards = results.map { it.short().uppercase() }.sorted()
            
            // ПОДРОБНОЕ ЛОГИРОВАНИЕ для отладки
            if (currentCards.isNotEmpty()) {
                Log.d(TAG, "📊 onResults: cards=${currentCards}, isResultSent=$isResultSent, lastDetected=$lastDetectedCards, stable=$stableFrameCounter")
            }
            
            if (isResultSent) {
                if (currentCards.isNotEmpty()) {
                    Log.d(TAG, "⛔ БЛОКИРОВАНО isResultSent=true (cards=$currentCards)")
                }
                return
            }
            
            // КРИТИЧНО: Игнорируем результаты сразу после reset() чтобы избежать захвата старых карт
            val timeSinceReset = System.currentTimeMillis() - resetTimestamp
            if (timeSinceReset < RESET_DELAY_MS) {
                if (currentCards.isNotEmpty()) {
                    Log.d(TAG, "⏳ Игнорируем результат (${timeSinceReset}ms после reset, нужно ${RESET_DELAY_MS}ms) cards=$currentCards")
                }
                return
            }
            
            // Callback для промежуточного состояния (1 карта отсканирована)
            if (currentCards.size == 1 && lastDetectedCards != currentCards) {
                Log.d(TAG, "📷 Отсканирована 1 карта: ${currentCards[0]}")
                listener.onCardScanned(results[0], 1)
                lastDetectedCards = currentCards
                stableFrameCounter = 0
            }
            
            // Финальная проверка (2 карты отсканированы)
            if (currentCards.size == REQUIRED_CARD_COUNT) {
                Log.d(TAG, "📷 Видим 2 карты: $currentCards (lastDetected=$lastDetectedCards, stable=$stableFrameCounter)")
                
                if (currentCards == lastDetectedCards) {
                    stableFrameCounter++
                    Log.d(TAG, "   ↳ Те же карты, stable=$stableFrameCounter/${STABLE_FRAMES_REQUIRED}")
                } else {
                    stableFrameCounter = 1
                    lastDetectedCards = currentCards
                    
                    // Callback для второй карты
                    Log.d(TAG, "📷 Отсканирована 2 карта: ${currentCards[1]}")
                    listener.onCardScanned(results[1], 2)
                }
                
                if (stableFrameCounter >= STABLE_FRAMES_REQUIRED) {
                    isResultSent = true
                    Log.d(TAG, "✅ ФИНАЛ! Обнаружено ${results.size} стабильных карт: $currentCards")
                    listener.onCardsDetected(results.take(2))
                }
            } else if (currentCards.size > REQUIRED_CARD_COUNT) {
                // Больше 2 карт - сбрасываем
                Log.d(TAG, "⚠️ Слишком много карт (${currentCards.size}): $currentCards - сбрасываем")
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
                Log.d(TAG, "✅ TextureView стал доступен: ${width}x${height}")
                
                // Create surface only once
                if (currentSurface == null) {
                    currentSurface = Surface(surface)
                }
                currentSurface?.let { cameraHelper?.addSurface(it, false) }
                
                // ВАЖНО! Если камера ждала когда TextureView станет готов - запускаем её СЕЙЧАС
                if (pendingStart) {
                    Log.d(TAG, "🚀 TextureView готов! Запускаем отложенную камеру...")
                    pendingStart = false
                    startCameraInternal()
                }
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
        Log.d(TAG, "🎬 USBScannerController.start() вызван")
        Log.d(TAG, "   TextureView available: ${textureView.isAvailable}")
        Log.d(TAG, "   TextureView size: ${textureView.width}x${textureView.height}")
        Log.d(TAG, "   Rotation: $cameraRotation")
        
        // Создаём CameraHelper только ОДИН РАЗ!
        if (cameraHelper == null) {
            cameraHelper = CameraHelper()
            cameraHelper?.setStateCallback(stateCallback)
            Log.d(TAG, "   🎬 CameraHelper создан впервые")
        } else {
            Log.d(TAG, "   ♻️ CameraHelper уже существует")
        }
        
        if (cardDetectorHelper == null) {
            cardDetectorHelper = CardDetectorHelper(context, detectorListener)
        }
        
        if (yuvToRgbConverter == null) {
            yuvToRgbConverter = YuvToRgbConverter(context)
        }
        
        // КРИТИЧНО! Проверяем готовность TextureView
        if (!textureView.isAvailable) {
            Log.d(TAG, "⏸️ TextureView НЕ готов (size=0x0) - ОТКЛАДЫВАЕМ запуск камеры")
            Log.d(TAG, "   Камера запустится автоматически в onSurfaceTextureAvailable")
            pendingStart = true
            return
        }
        
        // TextureView готов - запускаем камеру сразу
        Log.d(TAG, "✅ TextureView готов - запускаем камеру сразу")
        startCameraInternal()
    }
    
    private fun startCameraInternal() {
        Log.d(TAG, "🚀 startCameraInternal() - РЕАЛЬНЫЙ запуск камеры")
        
        // ПРИОРИТЕТ 1: Используем сохранённый currentDevice
        if (currentDevice != null) {
            Log.d(TAG, "   🎬 Переоткрываем камеру (сохранённый device): ${currentDevice?.productName}")
            Log.d(TAG, "   Calling selectDevice()...")
            cameraHelper?.selectDevice(currentDevice)
            Log.d(TAG, "   selectDevice() returned. Waiting for onDeviceOpen callback...")
        } 
        // ПРИОРИТЕТ 2: Если device нет, берём из deviceList
        else {
            val deviceList = cameraHelper?.deviceList
            Log.d(TAG, "   Device list size: ${deviceList?.size ?: 0}")
            if (deviceList != null && deviceList.isNotEmpty()) {
                val freshDevice = deviceList[0]
                currentDevice = freshDevice  // Сохраняем для будущих перезапусков
                Log.d(TAG, "   🎬 Первый запуск камеры: ${freshDevice.productName}")
                Log.d(TAG, "   Calling selectDevice()...")
                cameraHelper?.selectDevice(freshDevice)
                Log.d(TAG, "   selectDevice() returned. Waiting for onDeviceOpen callback...")
            } else {
                Log.e(TAG, "   ❌ USB камера не найдена в deviceList!")
            }
        }
    }
    
    fun stopPreview() {
        cameraHelper?.stopPreview()
        cameraHelper?.closeCamera()
        
        // НЕ очищаем currentDevice! Иначе при повторном start() будет запрос разрешения
        // currentDevice сохраняется для быстрого переоткрытия БЕЗ повторного диалога
        
        Log.d(TAG, "📷 USB Camera preview остановлен (device сохранён)")
    }
    
    fun reset() {
        stableFrameCounter = 0
        lastDetectedCards = null
        isResultSent = false
        isProcessing = false
        frameCounter = 0
        
        // КРИТИЧНО: Устанавливаем timestamp для игнорирования результатов после reset()
        // Это предотвращает захват старых карт которые могут быть видны камере
        resetTimestamp = System.currentTimeMillis()
        
        Log.d(TAG, "🔄 USB Scanner сброшен (игнорируем результаты ${RESET_DELAY_MS}ms)")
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
        private const val STABLE_FRAMES_REQUIRED = 2  // Минимальная стабильность для предотвращения false positives
    }
}
