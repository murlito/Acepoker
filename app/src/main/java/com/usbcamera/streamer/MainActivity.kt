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
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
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
    
    // Автозахват карт
    private var lastCaptureTime1 = 0L  // Левая ячейка
    private var lastCaptureTime2 = 0L  // Правая ячейка
    private val captureDebounceMs = 2000L  // 2 секунды между захватами
    private var isOpenCVInitialized = false
    
    // Background thread для детекции круглых кодов
    private val detectionExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    
    // Декодер круглых штрих-кодов (ЦВЕТНАЯ система с 4 цветами!)
    private var barcodeDecoder: ColorBarcodeDecoder? = null
    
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
            
            // Инициализация OpenCV
            if (OpenCVLoader.initDebug()) {
                Log.d(TAG, "✅ OpenCV initialized successfully")
                isOpenCVInitialized = true
                barcodeDecoder = ColorBarcodeDecoder()
                Log.d(TAG, "✅ Color Barcode Decoder initialized (4 цвета: черный, красный, синий, зеленый!)")
            } else {
                Log.e(TAG, "❌ OpenCV initialization failed")
                Toast.makeText(this, "OpenCV init failed", Toast.LENGTH_SHORT).show()
            }
            
            Log.d(TAG, "MainActivity created - Color Barcode Scanner 📹")
            Toast.makeText(this, "Color Barcode Scanner 🎨 (4 цвета!)", Toast.LENGTH_SHORT).show()
            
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
                        
                        // 🎯 АВТОФОКУС - включаем для четкого изображения!
                        try {
                            Log.d(TAG, "🎯 Enabling autofocus...")
                            camera.setAutoFocus(true)
                            Log.d(TAG, "✅ Autofocus enabled!")
                        } catch (e: Exception) {
                            Log.w(TAG, "⚠️ Autofocus not supported by this camera: ${e.message}")
                        }
                        
                        // 🔧 Дополнительные настройки для лучшего качества
                        try {
                            Log.d(TAG, "🔧 Setting camera parameters...")
                            
                            // Увеличиваем резкость для четких границ
                            camera.setSharpness(100)
                            Log.d(TAG, "✅ Sharpness set to 100")
                            
                            // Устанавливаем контраст для лучшего выделения черного/белого
                            camera.setContrast(80)
                            Log.d(TAG, "✅ Contrast set to 80")
                            
                        } catch (e: Exception) {
                            Log.w(TAG, "⚠️ Some camera parameters not supported: ${e.message}")
                        }
                        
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
    
    // ⚡ ОПТИМИЗАЦИЯ: счетчик кадров для пропуска
    private var frameCounter = 0
    
    private val mIFrameCallback = IFrameCallback { frame ->
        if (frame != null) {
            try {
                val data = ByteArray(frame.remaining())
                frame.get(data)
                
                if (isStreaming) {
                    streamingServer?.updateFrame(data)
                }
                
                // ⚡ УСКОРЕНИЕ: обрабатываем только каждый 2-й кадр (в 2 раза быстрее!)
                frameCounter++
                if (frameCounter % 2 == 0) {
                    // Обновляем превью камеры и автозахват
                    val dataCopy = data.copyOf()
                    if (!isDestroyed && !isFinishing) {
                        runOnUiThread {
                            updateLiveCameraView(dataCopy, PREVIEW_WIDTH, PREVIEW_HEIGHT)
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
    
    private fun updateLiveCameraView(yuvData: ByteArray, width: Int, height: Int) {
        try {
            val bitmap = yuvToBitmap(yuvData, width, height) ?: return
            
            // Разделяем кадр на две половины
            val halfWidth = bitmap.width / 2
            
            // Левая ячейка = левая половина кадра
            val leftHalf = Bitmap.createBitmap(bitmap, 0, 0, halfWidth, bitmap.height)
            binding.card1Image.setImageBitmap(leftHalf)
            
            // Правая ячейка = правая половина кадра
            val rightHalf = Bitmap.createBitmap(bitmap, halfWidth, 0, halfWidth, bitmap.height)
            binding.card2Image.setImageBitmap(rightHalf)
            
            // Автоматическая детекция и захват карт (в фоновом потоке!)
            if (isOpenCVInitialized) {
                // Создаём копии для фонового потока
                val leftCopy = leftHalf.copy(leftHalf.config, false)
                val rightCopy = rightHalf.copy(rightHalf.config, false)
                
                detectionExecutor.submit {
                    try {
                        detectAndCaptureCards(leftCopy, rightCopy)
                    } finally {
                        // Освобождаем копии после детекции
                        leftCopy.recycle()
                        rightCopy.recycle()
                    }
                }
            }
            
            bitmap.recycle()
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error updating live camera view", e)
        }
    }
    
    private fun detectAndCaptureCards(leftHalf: Bitmap, rightHalf: Bitmap) {
        try {
            val currentTime = System.currentTimeMillis()
            val decoder = barcodeDecoder ?: return
            
            // Проверяем левую половину на круглые штрих-коды
            if (currentTime - lastCaptureTime1 >= captureDebounceMs) {
                val leftBarcodes = decoder.detectAndDecode(leftHalf)
                if (leftBarcodes.isNotEmpty()) {
                    val cardName = leftBarcodes[0].cardName
                    val captureCopy = leftHalf.copy(leftHalf.config, false)
                    captureCard(captureCopy, cardName = cardName, isLeftCard = true)
                    lastCaptureTime1 = currentTime
                    Log.d(TAG, "🎴 Left card captured: $cardName")
                }
            }
            
            // Проверяем правую половину на круглые штрих-коды
            if (currentTime - lastCaptureTime2 >= captureDebounceMs) {
                val rightBarcodes = decoder.detectAndDecode(rightHalf)
                if (rightBarcodes.isNotEmpty()) {
                    val cardName = rightBarcodes[0].cardName
                    val captureCopy = rightHalf.copy(rightHalf.config, false)
                    captureCard(captureCopy, cardName = cardName, isLeftCard = false)
                    lastCaptureTime2 = currentTime
                    Log.d(TAG, "🎴 Right card captured: $cardName")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in detectAndCaptureCards", e)
        }
    }
    
    private fun hasWhiteRectangle(bitmap: Bitmap): Boolean {
        val mat = Mat()
        val gray = Mat()
        val blurred = Mat()
        val thresh = Mat()
        val hierarchy = Mat()
        
        try {
            // Конвертируем Bitmap в OpenCV Mat
            Utils.bitmapToMat(bitmap, mat)
            
            // Конвертируем в оттенки серого
            Imgproc.cvtColor(mat, gray, Imgproc.COLOR_BGR2GRAY)
            
            // Размытие для уменьшения шума
            Imgproc.GaussianBlur(gray, blurred, Size(5.0, 5.0), 0.0)
            
            // Adaptive threshold для выделения белых областей
            Imgproc.adaptiveThreshold(
                blurred, thresh, 255.0,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY,
                11, 2.0
            )
            
            // Находим контуры
            val contours = ArrayList<MatOfPoint>()
            Imgproc.findContours(
                thresh, contours, hierarchy,
                Imgproc.RETR_EXTERNAL,
                Imgproc.CHAIN_APPROX_SIMPLE
            )
            
            // Ищем прямоугольник с соотношением сторон ~1.4 (игральная карта)
            val minArea = bitmap.width * bitmap.height * 0.1  // Минимум 10% от кадра
            val targetAspectRatio = 1.4
            val aspectRatioTolerance = 0.3
            
            for (contour in contours) {
                val area = Imgproc.contourArea(contour)
                if (area < minArea) {
                    contour.release()
                    continue
                }
                
                val rect = Imgproc.boundingRect(contour)
                val aspectRatio = rect.height.toDouble() / rect.width.toDouble()
                
                // Проверяем соотношение сторон (карта вертикальная: ~1.4)
                if (Math.abs(aspectRatio - targetAspectRatio) < aspectRatioTolerance) {
                    // Проверяем яркость (белая рамка)
                    val roi = gray.submat(rect)
                    val mean = Core.mean(roi)
                    roi.release()
                    
                    // Если средняя яркость > 180 (белая область)
                    if (mean.`val`[0] > 180) {
                        Log.d(TAG, "🎴 White rectangle detected! Area: $area, Aspect: $aspectRatio, Brightness: ${mean.`val`[0]}")
                        contour.release()
                        return true
                    }
                }
                
                contour.release()
            }
            
            return false
            
        } catch (e: Exception) {
            Log.e(TAG, "Error in hasWhiteRectangle", e)
            return false
        } finally {
            // Всегда освобождаем ресурсы
            mat.release()
            gray.release()
            blurred.release()
            thresh.release()
            hierarchy.release()
        }
    }
    
    private fun captureCard(bitmap: Bitmap, cardName: String, isLeftCard: Boolean) {
        try {
            runOnUiThread {
                // Bitmap уже является копией, сделанной в detectAndCaptureCards
                if (isLeftCard) {
                    binding.capturedCard1Image.setImageBitmap(bitmap)
                    binding.capturedCard1Label.text = cardName
                } else {
                    binding.capturedCard2Image.setImageBitmap(bitmap)
                    binding.capturedCard2Label.text = cardName
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error capturing card", e)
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
            val yuvImage = YuvImage(yuvData, ImageFormat.NV21, width, height, null)
            val out = ByteArrayOutputStream()
            yuvImage.compressToJpeg(Rect(0, 0, width, height), 75, out)
            val imageBytes = out.toByteArray()
            BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
        } catch (e: Exception) {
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
        super.onDestroy()
    }
}
