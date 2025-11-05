package com.usbcamera.streamer

import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.usb.UsbDevice
import android.net.wifi.WifiManager
import android.os.Bundle
import android.text.format.Formatter
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.serenegiant.usb.IFrameCallback
import com.serenegiant.usb.USBMonitor
import com.serenegiant.usb.UVCCamera
import com.usbcamera.streamer.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity(), TextureView.SurfaceTextureListener {
    
    private lateinit var binding: ActivityMainBinding
    private val mSync = Any()
    
    private var mUSBMonitor: USBMonitor? = null
    private var mUVCCamera: UVCCamera? = null
    private var mPreviewSurface: Surface? = null
    
    private var streamingServer: StreamingServer? = null
    private var isStreaming = false
    private val streamPort = 8080
    
    private val uncaughtExceptionHandler = Thread.UncaughtExceptionHandler { thread, throwable ->
        if (throwable is SecurityException && throwable.message?.contains("getSerialNumber") == true) {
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
            
            setupUI()
            initCamera()
        } catch (e: Exception) {
            e.printStackTrace()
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
                e.printStackTrace()
            }
        }
        
        val ipAddress = getLocalIpAddress()
        if (ipAddress.isNotEmpty()) {
            binding.ipAddressText.text = "http://$ipAddress:$streamPort"
        }
    }
    
    private fun initCamera() {
        try {
            mUSBMonitor = USBMonitor(this, mOnDeviceConnectListener)
            
            Thread {
                try {
                    Thread.sleep(500)
                    runOnUiThread {
                        try {
                            mUSBMonitor?.register()
                            Toast.makeText(this, "USB Monitor initialized", Toast.LENGTH_SHORT).show()
                        } catch (e: SecurityException) {
                            if (!e.message.toString().contains("getSerialNumber")) {
                                throw e
                            }
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }.start()
            
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Failed to initialize USB Monitor: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
    
    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
    }
    
    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
    }
    
    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        synchronized(mSync) {
            releaseCamera()
        }
        return true
    }
    
    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
    }
    
    private val mOnDeviceConnectListener = object : USBMonitor.OnDeviceConnectListener {
        override fun onAttach(device: UsbDevice?) {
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
            runOnUiThread {
                binding.statusText.text = "Connecting camera..."
                Toast.makeText(this@MainActivity, "Permission granted, opening camera...", Toast.LENGTH_SHORT).show()
            }
            
            synchronized(mSync) {
                releaseCamera()
            }
            
            Thread {
                try {
                    val camera = UVCCamera()
                    camera.open(ctrlBlock)
                    
                    runOnUiThread {
                        Toast.makeText(this@MainActivity, "Camera opened! Setting up preview...", Toast.LENGTH_SHORT).show()
                    }
                    
                    if (mPreviewSurface != null) {
                        mPreviewSurface?.release()
                        mPreviewSurface = null
                    }
                    
                    try {
                        camera.setPreviewSize(
                            UVCCamera.DEFAULT_PREVIEW_WIDTH, 
                            UVCCamera.DEFAULT_PREVIEW_HEIGHT, 
                            UVCCamera.FRAME_FORMAT_MJPEG
                        )
                    } catch (e: IllegalArgumentException) {
                        try {
                            camera.setPreviewSize(
                                UVCCamera.DEFAULT_PREVIEW_WIDTH, 
                                UVCCamera.DEFAULT_PREVIEW_HEIGHT, 
                                UVCCamera.DEFAULT_PREVIEW_MODE
                            )
                        } catch (e1: IllegalArgumentException) {
                            camera.destroy()
                            runOnUiThread {
                                binding.statusText.text = "Failed to set preview size"
                                Toast.makeText(this@MainActivity, "Camera configuration failed", Toast.LENGTH_LONG).show()
                            }
                            return@Thread
                        }
                    }
                    
                    runOnUiThread {
                        val st = binding.cameraView.surfaceTexture
                        if (st != null) {
                            mPreviewSurface = Surface(st)
                            camera.setPreviewDisplay(mPreviewSurface)
                            
                            camera.setFrameCallback(mIFrameCallback, UVCCamera.PIXEL_FORMAT_YUV420SP)
                            
                            camera.startPreview()
                            
                            synchronized(mSync) {
                                mUVCCamera = camera
                            }
                            
                            binding.statusText.text = "USB camera connected"
                            binding.streamButton.isEnabled = true
                            Toast.makeText(this@MainActivity, "Camera connected successfully!", Toast.LENGTH_SHORT).show()
                        } else {
                            camera.destroy()
                            binding.statusText.text = "SurfaceTexture not ready"
                            Toast.makeText(this@MainActivity, "Display surface not ready", Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    runOnUiThread {
                        val errorMsg = "Camera error: ${e.message}"
                        binding.statusText.text = errorMsg
                        Toast.makeText(this@MainActivity, errorMsg, Toast.LENGTH_LONG).show()
                    }
                }
            }.start()
        }
        
        override fun onDisconnect(device: UsbDevice?, ctrlBlock: USBMonitor.UsbControlBlock?) {
            runOnUiThread {
                Toast.makeText(this@MainActivity, "USB Camera disconnected", Toast.LENGTH_SHORT).show()
                binding.statusText.text = "No USB camera detected"
                binding.streamButton.isEnabled = false
                if (isStreaming) {
                    stopStreaming()
                }
            }
            synchronized(mSync) {
                releaseCamera()
            }
        }
        
        override fun onDettach(device: UsbDevice?) {
            runOnUiThread {
                Toast.makeText(this@MainActivity, "USB Camera detached", Toast.LENGTH_SHORT).show()
            }
        }
        
        override fun onCancel(device: UsbDevice?) {
            runOnUiThread {
                Toast.makeText(this@MainActivity, "Permission denied for camera", Toast.LENGTH_SHORT).show()
                binding.statusText.text = "Camera permission denied"
            }
        }
    }
    
    private val mIFrameCallback = IFrameCallback { frame ->
        if (isStreaming && frame != null) {
            try {
                val data = ByteArray(frame.remaining())
                frame.get(data)
                streamingServer?.updateFrame(data)
                frame.clear()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    
    private fun releaseCamera() {
        synchronized(mSync) {
            mUVCCamera?.let { camera ->
                try {
                    camera.stopPreview()
                    camera.setFrameCallback(null, 0)
                    camera.close()
                    camera.destroy()
                } catch (e: Exception) {
                    e.printStackTrace()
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
            binding.streamButton.text = "Stop Streaming"
            binding.streamButton.backgroundTintList = getColorStateList(R.color.red)
            binding.ipAddressText.visibility = View.VISIBLE
            binding.infoText.visibility = View.VISIBLE
            
            Toast.makeText(this, "Streaming started on port $streamPort", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Failed to start streaming: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
    
    private fun stopStreaming() {
        streamingServer?.stop()
        streamingServer = null
        
        isStreaming = false
        binding.streamButton.text = "Start Streaming"
        binding.streamButton.backgroundTintList = getColorStateList(R.color.green)
        binding.ipAddressText.visibility = View.GONE
        binding.infoText.visibility = View.GONE
        
        Toast.makeText(this, "Streaming stopped", Toast.LENGTH_SHORT).show()
    }
    
    private fun getLocalIpAddress(): String {
        return try {
            val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val ipAddress = wifiManager.connectionInfo.ipAddress
            Formatter.formatIpAddress(ipAddress)
        } catch (e: Exception) {
            e.printStackTrace()
            ""
        }
    }
    
    override fun onStart() {
        super.onStart()
        synchronized(mSync) {
            try {
                mUVCCamera?.startPreview()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    
    override fun onStop() {
        synchronized(mSync) {
            try {
                mUVCCamera?.stopPreview()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        super.onStop()
    }
    
    override fun onDestroy() {
        synchronized(mSync) {
            releaseCamera()
            try {
                mUSBMonitor?.unregister()
                mUSBMonitor?.destroy()
            } catch (e: Exception) {
                e.printStackTrace()
            }
            mUSBMonitor = null
        }
        streamingServer?.stop()
        super.onDestroy()
    }
}
