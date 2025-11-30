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
    
    private var isProcessing = false
    
    private var currentDevice: UsbDevice? = null
    private var currentWidth = 640
    private var currentHeight = 480
    private var currentSurface: Surface? = null
    private var frameCounter = 0
    
    // Progressive scanning state
    private val emittedCards = mutableSetOf<String>()  // Отсканированные карты (dedupe)
    private val emittedGCards = mutableListOf<GCard>()  // GCard объекты для final callback
    private val cardStability = mutableMapOf<String, Int>()  // Счетчик стабильности для каждой карты
    private var scanningPaused = false
    private var targetCardCount = 3  // Для автопаузы после N карт
    
    // Frame callback for QR scanning
    private val frameCallback = IFrameCallback { frame ->
        // Process every frame for better QR detection (no skip)
        if (isProcessing || scanningPaused) {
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
            // ТОЛЬКО сохраняем device, НЕ вызываем selectDevice!
            // selectDevice будет вызван из start() когда нужно
            currentDevice = device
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
            if (scanningPaused) return
            
            val currentCardsInFrame = results.map { it.short().uppercase() }.toSet()
            
            // Проверяем каждую карту из результата
            for (detectedCardCode in currentCardsInFrame) {
                if (detectedCardCode in emittedCards) {
                    // Карта уже отсканирована - сбрасываем её счетчик (она не исчезла!)
                    cardStability.remove(detectedCardCode)
                    continue
                }
                
                // Увеличиваем счетчик стабильности для НОВОЙ карты
                val count = cardStability.getOrDefault(detectedCardCode, 0) + 1
                cardStability[detectedCardCode] = count
                
                // Если карта стабильна >= STABLE_FRAMES → отправляем
                if (count >= STABLE_FRAMES_REQUIRED) {
                    emittedCards.add(detectedCardCode)
                    cardStability.remove(detectedCardCode)
                    
                    // Находим GCard для этой карты
                    val gCard = results.find { it.short().uppercase() == detectedCardCode }
                    gCard?.let {
                        emittedGCards.add(it)  // Кешируем для final callback
                        Log.d(TAG, "✅ Новая стабильная карта: $detectedCardCode (${emittedCards.size}/$targetCardCount)")
                        listener.onCardScanned(it, emittedCards.size)
                    }
                    
                    // Если набрали targetCardCount → вызываем final callback и автопауза
                    if (emittedCards.size >= targetCardCount) {
                        Log.d(TAG, "🎯 Достигнут лимит карт ($targetCardCount), вызываем final callback")
                        listener.onCardsDetected(emittedGCards.toList())  // Final callback
                        pauseScanning()
                        break
                    }
                }
            }
            
            // Сбрасываем стабильность для карт которые исчезли из кадра
            cardStability.keys.retainAll(currentCardsInFrame)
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
    
    /**
     * Запуск background сканирования (камера работает непрерывно, карты показываются по мере детектирования)
     * @param targetCount Количество карт после которого произойдет автопауза (Flop=3, Turn=1, River=1)
     * @param existingBoardCards Карты уже на борде (для дедупликации между FLOP/TURN/RIVER)
     *        Формат борда: "sa" (suit+rank), формат GCard.short(): "as" (rank+suit)
     */
    fun startBackgroundScanning(targetCount: Int, existingBoardCards: List<String> = emptyList()) {
        scanningPaused = false
        emittedCards.clear()
        emittedGCards.clear()
        cardStability.clear()
        targetCardCount = targetCount
        
        // Добавляем существующие карты борда в emittedCards для дедупликации
        existingBoardCards.forEach { cardCode ->
            val normalized = normalizeCardCode(cardCode)
            if (normalized.isNotEmpty()) {
                emittedCards.add(normalized)
                Log.d(TAG, "🚫 Карта $cardCode -> $normalized уже на борде - исключена из сканирования")
            } else {
                Log.w(TAG, "⚠️ Невалидный формат карты борда: '$cardCode' - пропущена")
            }
        }
        
        Log.d(TAG, "🎬 Background scanning started, target: $targetCount cards, excluded: ${existingBoardCards.size}")
        start()  // Ensure camera is running
    }
    
    /**
     * Пауза сканирования (камера продолжает работать, но карты не детектируются)
     */
    fun pauseScanning() {
        scanningPaused = true
        Log.d(TAG, "⏸️ Scanning paused")
    }
    
    /**
     * Возобновить сканирование
     */
    fun resumeScanning() {
        scanningPaused = false
        Log.d(TAG, "▶️ Scanning resumed")
    }
    
    /**
     * Deprecated: Use startBackgroundScanning() instead
     */
    @Deprecated("Use startBackgroundScanning()")
    fun startScan(cardCount: Int, timeoutMs: Long = 30000) {
        startBackgroundScanning(cardCount)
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
        
        // ПРИОРИТЕТ 1: Используем сохранённый currentDevice
        if (currentDevice != null) {
            // selectDevice автоматически проверит разрешение:
            // - Если разрешение уже есть → откроет камеру БЕЗ диалога
            // - Если нет разрешения → покажет диалог (только первый раз)
            Log.d(TAG, "🎬 Переоткрываем камеру (сохранённый device): ${currentDevice?.productName}")
            cameraHelper?.selectDevice(currentDevice)
        } 
        // ПРИОРИТЕТ 2: Если device нет, берём из deviceList
        else {
            val deviceList = cameraHelper?.deviceList
            if (deviceList != null && deviceList.isNotEmpty()) {
                val freshDevice = deviceList[0]
                currentDevice = freshDevice  // Сохраняем для будущих перезапусков
                Log.d(TAG, "🎬 Первый запуск камеры: ${freshDevice.productName}")
                cameraHelper?.selectDevice(freshDevice)
            } else {
                Log.d(TAG, "⚠️ USB камера не найдена, ждём подключения...")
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
        emittedCards.clear()
        emittedGCards.clear()
        cardStability.clear()
        scanningPaused = false
        isProcessing = false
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
    
    /**
     * Нормализует код карты к формату GCard.short().uppercase(): "AS", "KH", "TS" и т.д.
     * Поддерживает оба формата входных данных:
     * - suit+rank: "sa", "s10", "hk" 
     * - rank+suit: "as", "10s", "kh"
     * Выход: rank+suit uppercase ("AS", "TS", "KH")
     */
    private fun normalizeCardCode(cardCode: String): String {
        val code = cardCode.trim().replace(" ", "").lowercase()
        if (code.length < 2) return ""
        
        val validSuits = setOf('s', 'h', 'd', 'c')
        val validRanks = setOf("a", "k", "q", "j", "t", "10", "2", "3", "4", "5", "6", "7", "8", "9")
        
        // Определяем формат и извлекаем rank/suit
        val (rank, suit) = when {
            // Формат suit+rank ("sa", "s10", "hk"): первый символ - масть
            code[0] in validSuits -> {
                var r = code.substring(1)
                if (r !in validRanks) return ""  // Невалидный rank
                if (r == "10") r = "t"  // Нормализуем десятку
                r to code[0]
            }
            
            // Формат rank+suit ("as", "10s", "kh"): последний символ - масть
            code.last() in validSuits -> {
                var r = code.dropLast(1)
                if (r !in validRanks) return ""  // Невалидный rank
                if (r == "10") r = "t"  // Нормализуем десятку
                r to code.last()
            }
            
            else -> return ""  // Неизвестный формат
        }
        
        return "$rank$suit".uppercase()
    }
    
    companion object {
        private const val TAG = "USBScannerController"
        private const val STABLE_FRAMES_REQUIRED = 2  // Минимальная стабильность для предотвращения false positives
    }
}
