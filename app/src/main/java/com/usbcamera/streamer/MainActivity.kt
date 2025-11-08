package com.usbcamera.streamer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.graphics.YuvImage
import android.hardware.usb.UsbDevice
import android.net.wifi.WifiManager
import android.os.Bundle
import android.text.format.Formatter
import android.util.Log
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.serenegiant.usb.IFrameCallback
import com.serenegiant.usb.USBMonitor
import com.serenegiant.usb.UVCCamera
import com.usbcamera.streamer.databinding.ActivityMainBinding
import java.io.ByteArrayOutputStream

class MainActivity : AppCompatActivity(), TextureView.SurfaceTextureListener {
    
    companion object {
        private const val TAG = "USBCameraStreamer"
        private const val PREVIEW_WIDTH = 640
        private const val PREVIEW_HEIGHT = 480
    }
    
    private lateinit var binding: ActivityMainBinding
    private val mSync = Any()
    
    private var mUSBMonitor: USBMonitor? = null
    private var mUVCCamera: UVCCamera? = null
    private var mPreviewSurface: Surface? = null
    private var mPendingControlBlock: USBMonitor.UsbControlBlock? = null
    private var isSurfaceReady = false
    
    private var streamingServer: StreamingServer? = null
    private var isStreaming = false
    private val streamPort = 8080
    
    private var currentZoom = 1.0f
    private val zoomStep = 0.2f
    private val minZoom = 1.0f
    private val maxZoom = 3.0f
    
    private var cardDetectorYolo: CardDetectorYolo? = null
    private var lastDetectionTime = 0L
    private val detectionInterval = 500L
    private val detectionExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    
    private val uncaughtExceptionHandler = Thread.UncaughtExceptionHandler { thread, throwable ->
        if (throwable is SecurityException && throwable.message?.contains("getSerialNumber") == true) {
            Log.w(TAG, "Ignoring SecurityException for getSerialNumber on Android 10+")
            return@UncaughtExceptionHandler
        }
        Thread.getDefaultUncaughtExceptionHandler()?.uncaughtException(thread, throwable)
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        Thread.setDefaultUncaughtExceptionHandler(uncaughtExceptionHandler)
        
        try {
            binding = ActivityMainBinding.inflate(layoutInflater)
            setContentView(binding.root)
            
            Log.d(TAG, "MainActivity created")
            
            try {
                cardDetectorYolo = CardDetectorYolo(this)
                Toast.makeText(this, "YOLOv8 Card Recognition ENABLED! 🎴✨", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Log.e(TAG, "⚠️ Failed to initialize YOLO detector - camera will work without card detection", e)
                cardDetectorYolo = null
                Toast.makeText(this, "⚠️ Card detection disabled (model error). Camera only mode.", Toast.LENGTH_LONG).show()
            }
            
            setupUI()
            initCamera()
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing app", e)
            Toast.makeText(this, "Error initializing app: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
    
    private fun setupUI() {
        binding.cameraView.surfaceTextureListener = this
        
        binding.streamButton.setOnClickListener {
            if (isStreaming) {
                stopStreaming()
            } else {
                startStreaming()
            }
        }
        
        binding.retryButton.setOnClickListener {
            Log.d(TAG, "Retry button clicked")
            Toast.makeText(this, "Retrying camera connection...", Toast.LENGTH_SHORT).show()
            synchronized(mSync) {
                releaseCamera()
            }
            try {
                mUSBMonitor?.unregister()
                mUSBMonitor?.destroy()
                mUSBMonitor = null
                initCamera()
            } catch (e: Exception) {
                Log.e(TAG, "Error during retry", e)
            }
        }
        
        binding.zoomOutButton.setOnClickListener {
            adjustZoom(-1)
        }
        
        binding.zoomInButton.setOnClickListener {
            adjustZoom(1)
        }
        
        val ipAddress = getLocalIpAddress()
        if (ipAddress.isNotEmpty()) {
            binding.ipAddressText.text = "http://$ipAddress:$streamPort"
        }
    }
    
    private fun adjustZoom(direction: Int) {
        val newZoom = if (direction > 0) {
            (currentZoom + zoomStep).coerceAtMost(maxZoom)
        } else {
            (currentZoom - zoomStep).coerceAtLeast(minZoom)
        }
        
        if (newZoom != currentZoom) {
            currentZoom = newZoom
            binding.cameraView.scaleX = currentZoom
            binding.cameraView.scaleY = currentZoom
            
            val zoomPercent = ((currentZoom - 1.0f) / (maxZoom - 1.0f) * 100).toInt()
            Toast.makeText(this, "Zoom: $zoomPercent%", Toast.LENGTH_SHORT).show()
            Log.d(TAG, "Digital zoom adjusted to: $currentZoom")
        }
    }
    
    private fun initCamera() {
        Log.d(TAG, "Initializing camera")
        try {
            mUSBMonitor = USBMonitor(this, mOnDeviceConnectListener)
            
            Thread {
                try {
                    Thread.sleep(500)
                    runOnUiThread {
                        try {
                            mUSBMonitor?.register()
                            Log.d(TAG, "USB Monitor registered")
                            Toast.makeText(this, "USB Monitor initialized", Toast.LENGTH_SHORT).show()
                        } catch (e: SecurityException) {
                            if (!e.message.toString().contains("getSerialNumber")) {
                                throw e
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error registering USB Monitor", e)
                }
            }.start()
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize USB Monitor", e)
            Toast.makeText(this, "Failed to initialize USB Monitor: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
    
    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        Log.d(TAG, "🟢🟢🟢 SurfaceTexture available: ${width}x${height}")
        Log.d(TAG, "🟢 TextureView visibility: ${binding.cameraView.visibility}, alpha: ${binding.cameraView.alpha}")
        synchronized(mSync) {
            isSurfaceReady = true
            surface.setDefaultBufferSize(PREVIEW_WIDTH, PREVIEW_HEIGHT)
            Log.d(TAG, "🟢 Buffer size set to: ${PREVIEW_WIDTH}x${PREVIEW_HEIGHT}")
            
            if (mPendingControlBlock != null) {
                Log.d(TAG, "🟢 Surface ready, opening pending camera")
                openCameraInternal(mPendingControlBlock!!)
                mPendingControlBlock = null
            } else {
                Log.d(TAG, "🟢 No pending camera control block")
            }
        }
    }
    
    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        Log.d(TAG, "SurfaceTexture size changed: ${width}x${height}")
        surface.setDefaultBufferSize(PREVIEW_WIDTH, PREVIEW_HEIGHT)
    }
    
    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        Log.d(TAG, "SurfaceTexture destroyed")
        synchronized(mSync) {
            isSurfaceReady = false
            releaseCamera()
        }
        return true
    }
    
    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
    }
    
    private val mOnDeviceConnectListener = object : USBMonitor.OnDeviceConnectListener {
        override fun onAttach(device: UsbDevice?) {
            Log.d(TAG, "USB device attached: ${device?.deviceName}")
            runOnUiThread {
                binding.statusText.text = "USB Camera attached!"
                Toast.makeText(this@MainActivity, "USB Camera detected, requesting permission...", Toast.LENGTH_SHORT).show()
            }
            try {
                mUSBMonitor?.requestPermission(device)
            } catch (e: SecurityException) {
                if (!e.message.toString().contains("getSerialNumber")) {
                    throw e
                }
            }
        }
        
        override fun onConnect(device: UsbDevice?, ctrlBlock: USBMonitor.UsbControlBlock?, createNew: Boolean) {
            Log.d(TAG, "🔵🔵🔵 USB device connected, permission granted")
            runOnUiThread {
                binding.statusText.text = "Connecting camera..."
                Toast.makeText(this@MainActivity, "Permission granted, opening camera...", Toast.LENGTH_SHORT).show()
            }
            
            synchronized(mSync) {
                releaseCamera()
                
                Log.d(TAG, "🔵 isSurfaceReady = $isSurfaceReady")
                if (isSurfaceReady) {
                    Log.d(TAG, "🔵 Surface ready, opening camera immediately")
                    openCameraInternal(ctrlBlock!!)
                } else {
                    Log.d(TAG, "🔵 Surface NOT ready, storing control block for later")
                    mPendingControlBlock = ctrlBlock
                    runOnUiThread {
                        Toast.makeText(this@MainActivity, "Waiting for display surface...", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        
        override fun onDisconnect(device: UsbDevice?, ctrlBlock: USBMonitor.UsbControlBlock?) {
            Log.d(TAG, "USB device disconnected")
            runOnUiThread {
                Toast.makeText(this@MainActivity, "USB Camera disconnected", Toast.LENGTH_SHORT).show()
                binding.statusText.text = "No USB camera detected"
                binding.streamButton.isEnabled = false
                if (isStreaming) {
                    stopStreaming()
                }
            }
            synchronized(mSync) {
                mPendingControlBlock = null
                releaseCamera()
            }
        }
        
        override fun onDettach(device: UsbDevice?) {
            Log.d(TAG, "USB device detached")
            runOnUiThread {
                Toast.makeText(this@MainActivity, "USB Camera detached", Toast.LENGTH_SHORT).show()
            }
        }
        
        override fun onCancel(device: UsbDevice?) {
            Log.d(TAG, "USB permission cancelled")
            runOnUiThread {
                Toast.makeText(this@MainActivity, "Permission denied for camera", Toast.LENGTH_SHORT).show()
                binding.statusText.text = "Camera permission denied"
            }
        }
    }
    
    private fun openCameraInternal(ctrlBlock: USBMonitor.UsbControlBlock) {
        Thread {
            var camera: UVCCamera? = null
            try {
                Log.d(TAG, "📹 Opening UVCCamera...")
                camera = UVCCamera()
                
                Log.d(TAG, "📹 Created UVCCamera instance, calling open()...")
                
                // Открываем камеру с таймаутом
                val openThread = Thread {
                    try {
                        camera.open(ctrlBlock)
                    } catch (e: Exception) {
                        Log.e(TAG, "❌ Exception in camera.open(): ${e.message}", e)
                    }
                }
                
                openThread.start()
                openThread.join(5000) // Ждём максимум 5 секунд
                
                if (openThread.isAlive) {
                    Log.e(TAG, "❌ camera.open() TIMEOUT after 5 seconds!")
                    openThread.interrupt()
                    camera?.destroy()
                    runOnUiThread {
                        binding.statusText.text = "Camera open timeout (5s)"
                        Toast.makeText(this@MainActivity, "Camera failed to open (timeout). Try different camera or restart device.", Toast.LENGTH_LONG).show()
                    }
                    return@Thread
                }
                
                Log.d(TAG, "✅ Camera.open() completed successfully!")
                
                Log.d(TAG, "📹 Setting preview size...")
                
                val previewStarted: Boolean = try {
                    Log.d(TAG, "📹 Trying ${PREVIEW_WIDTH}x${PREVIEW_HEIGHT} MJPEG")
                    camera.setPreviewSize(PREVIEW_WIDTH, PREVIEW_HEIGHT, UVCCamera.FRAME_FORMAT_MJPEG)
                    Log.d(TAG, "✅ Preview size set: ${PREVIEW_WIDTH}x${PREVIEW_HEIGHT} MJPEG")
                    true
                } catch (e: IllegalArgumentException) {
                    Log.w(TAG, "⚠️ ${PREVIEW_WIDTH}x${PREVIEW_HEIGHT} MJPEG not supported: ${e.message}")
                    
                    try {
                        Log.d(TAG, "📹 Trying default preview mode (${UVCCamera.DEFAULT_PREVIEW_WIDTH}x${UVCCamera.DEFAULT_PREVIEW_HEIGHT})")
                        camera.setPreviewSize(
                            UVCCamera.DEFAULT_PREVIEW_WIDTH, 
                            UVCCamera.DEFAULT_PREVIEW_HEIGHT, 
                            UVCCamera.DEFAULT_PREVIEW_MODE
                        )
                        Log.d(TAG, "✅ Preview size set: DEFAULT")
                        true
                    } catch (e2: IllegalArgumentException) {
                        Log.e(TAG, "❌ Failed to set any preview size", e2)
                        camera.destroy()
                        runOnUiThread {
                            binding.statusText.text = "Camera format not supported"
                            Toast.makeText(this@MainActivity, "Camera configuration failed: ${e2.message}", Toast.LENGTH_LONG).show()
                        }
                        return@Thread
                    }
                }
                
                if (!previewStarted) {
                    camera.destroy()
                    return@Thread
                }
                
                runOnUiThread {
                    val st = binding.cameraView.surfaceTexture
                    if (st != null) {
                        Log.d(TAG, "📺 SurfaceTexture available, starting preview")
                        
                        Log.d(TAG, "📺 Setting buffer size: ${PREVIEW_WIDTH}x${PREVIEW_HEIGHT}")
                        st.setDefaultBufferSize(PREVIEW_WIDTH, PREVIEW_HEIGHT)
                        
                        Log.d(TAG, "📺 Creating Surface...")
                        mPreviewSurface = Surface(st)
                        
                        Log.d(TAG, "📺 Setting preview display...")
                        camera.setPreviewDisplay(mPreviewSurface)
                        Log.d(TAG, "✅ Preview display set")
                        
                        Log.d(TAG, "📺 Setting frame callback...")
                        camera.setFrameCallback(mIFrameCallback, UVCCamera.PIXEL_FORMAT_YUV420SP)
                        Log.d(TAG, "✅ Frame callback set")
                        
                        try {
                            Log.d(TAG, "📺 Calling camera.startPreview()...")
                            camera.startPreview()
                            Log.d(TAG, "🎉 Preview started successfully!")
                            
                            synchronized(mSync) {
                                mUVCCamera = camera
                            }
                            
                            currentZoom = 1.0f
                            binding.cameraView.scaleX = currentZoom
                            binding.cameraView.scaleY = currentZoom
                            
                            binding.statusText.text = "USB camera connected"
                            binding.streamButton.isEnabled = true
                            Toast.makeText(this@MainActivity, "Camera connected successfully! 📹✨", Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Log.e(TAG, "❌ Failed to start preview: ${e.javaClass.simpleName}")
                            Log.e(TAG, "❌ Error message: ${e.message}")
                            Log.e(TAG, "❌ Stack trace: ${e.stackTraceToString()}")
                            camera.destroy()
                            binding.statusText.text = "Preview failed: ${e.message}"
                            Toast.makeText(this@MainActivity, "Failed to start preview: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                    } else {
                        Log.e(TAG, "❌ SurfaceTexture is null!")
                        camera.destroy()
                        binding.statusText.text = "SurfaceTexture not ready"
                        Toast.makeText(this@MainActivity, "Display surface not ready", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ Camera error: ${e.javaClass.simpleName}", e)
                Log.e(TAG, "❌ Error message: ${e.message}")
                Log.e(TAG, "❌ Full stack trace:", e)
                runOnUiThread {
                    val errorMsg = "Camera error: ${e.message}"
                    binding.statusText.text = errorMsg
                    Toast.makeText(this@MainActivity, errorMsg, Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }
    
    private val mIFrameCallback = IFrameCallback { frame ->
        if (frame != null) {
            try {
                val data = ByteArray(frame.remaining())
                frame.get(data)
                
                if (isStreaming) {
                    streamingServer?.updateFrame(data)
                }
                
                val currentTime = System.currentTimeMillis()
                if (cardDetectorYolo != null && currentTime - lastDetectionTime > detectionInterval) {
                    lastDetectionTime = currentTime
                    
                    val dataCopy = data.copyOf()
                    
                    detectionExecutor.execute {
                        try {
                            val detectedCards = cardDetectorYolo?.detectCards(dataCopy, PREVIEW_WIDTH, PREVIEW_HEIGHT)
                            
                            if (!isDestroyed && !isFinishing) {
                                runOnUiThread {
                                    if (detectedCards != null && detectedCards.isNotEmpty()) {
                                        Log.d(TAG, "🎯 UI Update: ${detectedCards.size} cards detected")
                                        updateCardsDisplay(detectedCards, dataCopy, PREVIEW_WIDTH, PREVIEW_HEIGHT)
                                    } else {
                                        clearCardsDisplay()
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "❌ Card detection error", e)
                        }
                    }
                }
                
                frame.clear()
            } catch (e: Exception) {
                Log.e(TAG, "Frame callback error", e)
            }
        }
    }
    
    private fun releaseCamera() {
        synchronized(mSync) {
            mUVCCamera?.let { camera ->
                try {
                    Log.d(TAG, "Releasing camera")
                    camera.stopPreview()
                    camera.setFrameCallback(null, 0)
                    camera.close()
                    camera.destroy()
                } catch (e: Exception) {
                    Log.e(TAG, "Error releasing camera", e)
                }
            }
            mUVCCamera = null
            
            mPreviewSurface?.release()
            mPreviewSurface = null
        }
    }
    
    private fun startStreaming() {
        try {
            streamingServer = StreamingServer(streamPort)
            streamingServer?.start()
            
            isStreaming = true
            binding.streamButton.text = "Stop"
            binding.streamButton.backgroundTintList = getColorStateList(R.color.red)
            binding.ipAddressText.visibility = View.VISIBLE
            binding.infoText.visibility = View.VISIBLE
            
            Log.d(TAG, "Streaming started on port $streamPort")
            Toast.makeText(this, "Streaming started on port $streamPort", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start streaming", e)
            Toast.makeText(this, "Failed to start streaming: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
    
    private fun stopStreaming() {
        streamingServer?.stop()
        streamingServer = null
        
        isStreaming = false
        binding.streamButton.text = "Start"
        binding.streamButton.backgroundTintList = getColorStateList(R.color.green)
        binding.ipAddressText.visibility = View.GONE
        binding.infoText.visibility = View.GONE
        
        Log.d(TAG, "Streaming stopped")
        Toast.makeText(this, "Streaming stopped", Toast.LENGTH_SHORT).show()
    }
    
    private fun updateCardsDisplay(cards: List<CardDetectorYolo.DetectedCard>, yuvData: ByteArray, width: Int, height: Int) {
        try {
            Log.d(TAG, "📝 updateCardsDisplay START: ${cards.size} cards, YUV size=${yuvData.size}, dims=${width}x${height}")
            
            Log.d(TAG, "🔄 Converting YUV to Bitmap...")
            val bitmap = yuvToBitmap(yuvData, width, height)
            if (bitmap == null) {
                Log.e(TAG, "❌ FAILED to convert YUV to Bitmap!")
                clearCardsDisplay()
                return
            }
            Log.d(TAG, "✅ Bitmap created: ${bitmap.width}x${bitmap.height}")
            
            val sortedCards = cards.sortedByDescending { it.confidence }
            Log.d(TAG, "📊 Sorted ${sortedCards.size} cards by confidence")
            
            if (sortedCards.isNotEmpty()) {
                val card1 = sortedCards[0]
                Log.d(TAG, "🎴 Card 1: ${card1.cardName} (${(card1.confidence * 100).toInt()}%) bounds=${card1.bounds}")
                val croppedCard1 = cropCardFromBitmap(bitmap, card1.bounds)
                Log.d(TAG, "✂️ Cropped Card 1: ${croppedCard1.width}x${croppedCard1.height}")
                binding.card1Image.setImageBitmap(croppedCard1)
                binding.card1Label.text = "${card1.cardName}\n${(card1.confidence * 100).toInt()}%"
                Log.d(TAG, "✅ Card 1 UI updated!")
            } else {
                binding.card1Image.setImageBitmap(null)
                binding.card1Label.text = "—"
            }
            
            if (sortedCards.size >= 2) {
                val card2 = sortedCards[1]
                Log.d(TAG, "🎴 Card 2: ${card2.cardName} (${(card2.confidence * 100).toInt()}%) bounds=${card2.bounds}")
                val croppedCard2 = cropCardFromBitmap(bitmap, card2.bounds)
                Log.d(TAG, "✂️ Cropped Card 2: ${croppedCard2.width}x${croppedCard2.height}")
                binding.card2Image.setImageBitmap(croppedCard2)
                binding.card2Label.text = "${card2.cardName}\n${(card2.confidence * 100).toInt()}%"
                Log.d(TAG, "✅ Card 2 UI updated!")
            } else {
                binding.card2Image.setImageBitmap(null)
                binding.card2Label.text = "—"
            }
            
            bitmap.recycle()
            Log.d(TAG, "✅✅✅ Cards display COMPLETE!")
            
        } catch (e: Exception) {
            Log.e(TAG, "❌❌❌ Error updating cards list: ${e.javaClass.simpleName}: ${e.message}", e)
            e.printStackTrace()
        }
    }
    
    @Suppress("DEPRECATION")
    private fun getLocalIpAddress(): String {
        return try {
            val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val ipAddress = wifiManager.connectionInfo.ipAddress
            Formatter.formatIpAddress(ipAddress)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting IP address", e)
            ""
        }
    }
    
    override fun onStart() {
        super.onStart()
        synchronized(mSync) {
            try {
                mUVCCamera?.startPreview()
            } catch (e: Exception) {
                Log.e(TAG, "Error in onStart", e)
            }
        }
    }
    
    override fun onStop() {
        synchronized(mSync) {
            try {
                mUVCCamera?.stopPreview()
            } catch (e: Exception) {
                Log.e(TAG, "Error in onStop", e)
            }
        }
        super.onStop()
    }
    
    private fun yuvToBitmap(yuvData: ByteArray, width: Int, height: Int): Bitmap? {
        return try {
            Log.d(TAG, "  → yuvToBitmap: Creating YuvImage (format=NV21, size=${yuvData.size})")
            val yuvImage = YuvImage(yuvData, ImageFormat.NV21, width, height, null)
            
            Log.d(TAG, "  → yuvToBitmap: Compressing to JPEG...")
            val out = ByteArrayOutputStream()
            val compressed = yuvImage.compressToJpeg(Rect(0, 0, width, height), 90, out)
            Log.d(TAG, "  → yuvToBitmap: Compress result=$compressed, JPEG size=${out.size()}")
            
            if (!compressed || out.size() == 0) {
                Log.e(TAG, "  ❌ yuvToBitmap: Failed to compress YUV to JPEG!")
                return null
            }
            
            val imageBytes = out.toByteArray()
            Log.d(TAG, "  → yuvToBitmap: Decoding JPEG bytes to Bitmap...")
            val bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
            
            if (bitmap == null) {
                Log.e(TAG, "  ❌ yuvToBitmap: BitmapFactory.decodeByteArray returned null!")
            } else {
                Log.d(TAG, "  ✅ yuvToBitmap: Success! Bitmap ${bitmap.width}x${bitmap.height}")
            }
            
            bitmap
        } catch (e: Exception) {
            Log.e(TAG, "  ❌ yuvToBitmap Exception: ${e.javaClass.simpleName}: ${e.message}", e)
            null
        }
    }
    
    private fun cropCardFromBitmap(bitmap: Bitmap, bounds: Rect): Bitmap {
        return try {
            val left = Math.max(0, bounds.left)
            val top = Math.max(0, bounds.top)
            val right = Math.min(bitmap.width, bounds.right)
            val bottom = Math.min(bitmap.height, bounds.bottom)
            val width = right - left
            val height = bottom - top
            
            if (width > 0 && height > 0) {
                Bitmap.createBitmap(bitmap, left, top, width, height)
            } else {
                bitmap
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error cropping card from bitmap", e)
            bitmap
        }
    }
    
    private fun clearCardsDisplay() {
        binding.card1Image.setImageBitmap(null)
        binding.card1Label.text = "—"
        binding.card2Image.setImageBitmap(null)
        binding.card2Label.text = "—"
    }
    
    override fun onDestroy() {
        synchronized(mSync) {
            releaseCamera()
            try {
                mUSBMonitor?.unregister()
                mUSBMonitor?.destroy()
            } catch (e: Exception) {
                Log.e(TAG, "Error destroying USB Monitor", e)
            }
            mUSBMonitor = null
        }
        streamingServer?.stop()
        detectionExecutor.shutdown()
        cardDetectorYolo?.release()
        super.onDestroy()
    }
}
