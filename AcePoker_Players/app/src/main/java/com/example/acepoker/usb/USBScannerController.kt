package com.example.acepoker.usb

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.hardware.usb.UsbDevice
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.example.acepoker.engine.CardDetectorHelper
import com.example.acepoker.game.GCard
import com.herohan.uvcapp.CameraHelper
import com.herohan.uvcapp.ICameraHelper
import com.serenegiant.usb.IFrameCallback
import java.io.ByteArrayOutputStream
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
        fun onError(error: String)
    }
    
    private var cameraHelper: ICameraHelper? = null
    private var cardDetectorHelper: CardDetectorHelper? = null
    
    private var stableFrameCounter = 0
    private var lastDetectedCards: List<String>? = null
    private var isResultSent = false
    private var isProcessing = false
    private var frameSkipCounter = 0
    
    private var currentDevice: UsbDevice? = null
    private var currentWidth = 640
    private var currentHeight = 480
    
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
        
        try {
            isProcessing = true
            
            // Convert NV21 ByteBuffer to Bitmap
            val bitmap = frame?.let { convertNV21ToBitmap(it, currentWidth, currentHeight) }
            
            if (bitmap != null) {
                // Process with QR scanner
                cardDetectorHelper?.detect(bitmap, 0)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error processing frame", e)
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
            
            // Add TextureView surface for rendering
            val surface = textureView.surfaceTexture?.let { Surface(it) }
            surface?.let { cameraHelper?.addSurface(it, false) }
            
            // Set frame callback for QR scanning (using NV21 format for Android compatibility)
            cameraHelper?.setFrameCallback(frameCallback, com.serenegiant.usb.UVCCamera.PIXEL_FORMAT_NV21)
            
            Log.d(TAG, "✅ USB Camera ready for scanning")
        }
        
        override fun onCameraClose(device: UsbDevice) {
            Log.d(TAG, "📷 USB Camera closed")
            
            // Remove surface
            val surface = textureView.surfaceTexture?.let { Surface(it) }
            surface?.let { cameraHelper?.removeSurface(it) }
        }
        
        override fun onDetach(device: UsbDevice) {
            Log.d(TAG, "📷 USB Camera detached")
            currentDevice = null
            listener.onError("USB камера отключена")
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
    
    init {
        // Lifecycle observer
        lifecycleOwner.lifecycle.addObserver(LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> registerUSB()
                Lifecycle.Event.ON_STOP -> unregisterUSB()
                Lifecycle.Event.ON_DESTROY -> shutdown()
                else -> {}
            }
        })
        
        // TextureView surface listener
        textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surface: android.graphics.SurfaceTexture, width: Int, height: Int) {
                cameraHelper?.addSurface(Surface(surface), false)
            }
            
            override fun onSurfaceTextureSizeChanged(surface: android.graphics.SurfaceTexture, width: Int, height: Int) {}
            
            override fun onSurfaceTextureDestroyed(surface: android.graphics.SurfaceTexture): Boolean {
                cameraHelper?.removeSurface(Surface(surface))
                return true
            }
            
            override fun onSurfaceTextureUpdated(surface: android.graphics.SurfaceTexture) {}
        }
    }
    
    fun start() {
        if (cameraHelper == null) {
            cameraHelper = CameraHelper()
            cameraHelper?.stateCallback = stateCallback
        }
        
        if (cardDetectorHelper == null) {
            cardDetectorHelper = CardDetectorHelper(context, detectorListener)
        }
        
        registerUSB()
    }
    
    fun stopPreview() {
        cameraHelper?.stopPreview()
        cameraHelper?.closeCamera()
        Log.d(TAG, "📷 USB Camera preview остановлен")
    }
    
    fun reset() {
        stableFrameCounter = 0
        lastDetectedCards = null
        isResultSent = false
        isProcessing = false
        frameSkipCounter = 0
        Log.d(TAG, "🔄 USB Scanner сброшен")
    }
    
    fun shutdown() {
        unregisterUSB()
        cameraHelper?.release()
        cameraHelper = null
        cardDetectorHelper?.clear()
        cardDetectorHelper = null
        Log.d(TAG, "🛑 USB Scanner выключен")
    }
    
    private fun registerUSB() {
        cameraHelper?.registerUSB()
        Log.d(TAG, "🔌 USB регистрация активирована")
    }
    
    private fun unregisterUSB() {
        cameraHelper?.unregisterUSB()
        Log.d(TAG, "🔌 USB регистрация деактивирована")
    }
    
    /**
     * Convert UVC frame (NV21 format) to Bitmap for ML Kit
     * NV21 = Y plane + interleaved VU plane
     */
    private fun convertNV21ToBitmap(frame: ByteBuffer, width: Int, height: Int): Bitmap? {
        return try {
            // Copy ByteBuffer to byte array
            val data = ByteArray(frame.remaining())
            frame.get(data)
            frame.rewind()
            
            // Convert NV21 to Bitmap using YuvImage
            val yuvImage = YuvImage(data, ImageFormat.NV21, width, height, null)
            val out = ByteArrayOutputStream()
            yuvImage.compressToJpeg(Rect(0, 0, width, height), 80, out)
            val imageBytes = out.toByteArray()
            
            android.graphics.BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
        } catch (e: Exception) {
            Log.e(TAG, "Error converting NV21 to Bitmap", e)
            null
        }
    }
    
    companion object {
        private const val TAG = "USBScannerController"
        private const val REQUIRED_CARD_COUNT = 2
        private const val STABLE_FRAMES_REQUIRED = 5
    }
}
