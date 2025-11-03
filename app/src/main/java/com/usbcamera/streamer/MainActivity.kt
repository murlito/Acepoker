package com.usbcamera.streamer

import android.content.Context
import android.hardware.usb.UsbDevice
import android.net.wifi.WifiManager
import android.os.Bundle
import android.text.format.Formatter
import android.view.Surface
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.jiangdg.usbcamera.UVCCameraHelper
import com.serenegiant.usb.common.AbstractUVCCameraHandler
import com.serenegiant.usb.widget.CameraViewInterface
import com.usbcamera.streamer.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity(), CameraViewInterface.Callback {
    
    private lateinit var binding: ActivityMainBinding
    private var mCameraHelper: UVCCameraHelper? = null
    private var streamingServer: StreamingServer? = null
    private var isStreaming = false
    private val streamPort = 8080
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        
        setupUI()
        initCamera()
        
        handleUsbIntent(intent)
    }
    
    override fun onNewIntent(intent: android.content.Intent?) {
        super.onNewIntent(intent)
        handleUsbIntent(intent)
    }
    
    private fun handleUsbIntent(intent: android.content.Intent?) {
        if (intent?.action == android.hardware.usb.UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            Toast.makeText(this, "USB Camera detected!", Toast.LENGTH_SHORT).show()
            binding.cameraView.postDelayed({
                checkForConnectedCameras()
            }, 500)
        }
    }
    
    private fun setupUI() {
        binding.streamButton.setOnClickListener {
            if (isStreaming) {
                stopStreaming()
            } else {
                startStreaming()
            }
        }
        
        binding.retryButton.setOnClickListener {
            Toast.makeText(this, "Retrying camera connection...", Toast.LENGTH_SHORT).show()
            tryConnectCamera()
        }
        
        val ipAddress = getLocalIpAddress()
        if (ipAddress.isNotEmpty()) {
            binding.ipAddressText.text = "http://$ipAddress:$streamPort"
        }
    }
    
    private fun initCamera() {
        binding.cameraView.setCallback(this)
        
        try {
            // Initialize camera helper with 3.x API
            mCameraHelper = UVCCameraHelper.getInstance()
            
            // Set camera builder configuration for better compatibility
            mCameraHelper?.setDefaultPreviewSize(640, 480)
            mCameraHelper?.setDefaultFrameFormat(UVCCameraHelper.FRAME_FORMAT_MJPEG)
            
            // Initialize USB monitor
            mCameraHelper?.initUSBMonitor(this, binding.cameraView, listener)
            
            // Set up frame callback for streaming
            mCameraHelper?.setOnPreviewFrameListener { data ->
                streamingServer?.updateFrame(data)
            }
            
            // Check for already-connected cameras
            binding.cameraView.postDelayed({
                checkForConnectedCameras()
            }, 500)
            
        } catch (e: Exception) {
            e.printStackTrace()
            runOnUiThread {
                binding.statusText.text = "Camera initialization failed: ${e.message}"
                Toast.makeText(this, "Error initializing camera", Toast.LENGTH_LONG).show()
            }
        }
    }
    
    private fun checkForConnectedCameras() {
        try {
            val deviceList = mCameraHelper?.getUsbDeviceList()
            if (deviceList != null && deviceList.isNotEmpty()) {
                runOnUiThread {
                    Toast.makeText(this, "Found ${deviceList.size} USB device(s)", Toast.LENGTH_SHORT).show()
                    binding.statusText.text = "USB camera detected, requesting permission..."
                }
                
                // Request permission for the first device
                try {
                    mCameraHelper?.requestPermission(0)
                } catch (e: SecurityException) {
                    runOnUiThread {
                        Toast.makeText(this, "Permission error, please reconnect camera", Toast.LENGTH_SHORT).show()
                    }
                }
            } else {
                runOnUiThread {
                    binding.statusText.text = "No USB camera detected"
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    
    private fun tryConnectCamera() {
        try {
            val deviceList = mCameraHelper?.getUsbDeviceList()
            
            if (deviceList == null || deviceList.isEmpty()) {
                runOnUiThread {
                    binding.statusText.text = "No USB camera detected. Please connect a camera."
                    Toast.makeText(this, "No USB camera found", Toast.LENGTH_SHORT).show()
                }
                return
            }
            
            runOnUiThread {
                binding.statusText.text = "Connecting to camera..."
                Toast.makeText(this, "Attempting to open camera...", Toast.LENGTH_SHORT).show()
            }
            
            // Try different configurations for better compatibility
            val resolutions = listOf(
                Pair(640, 480),   // VGA - most compatible
                Pair(1280, 720),  // 720p
                Pair(800, 600),   // SVGA
                Pair(1920, 1080)  // 1080p
            )
            
            var success = false
            for ((width, height) in resolutions) {
                if (success) break
                
                runOnUiThread {
                    Toast.makeText(this, "Trying ${width}x${height}...", Toast.LENGTH_SHORT).show()
                }
                
                try {
                    mCameraHelper?.updateResolution(width, height)
                    Thread.sleep(300)
                    mCameraHelper?.startPreview(binding.cameraView)
                    Thread.sleep(1000)
                    
                    if (mCameraHelper?.isCameraOpened == true) {
                        success = true
                        runOnUiThread {
                            binding.statusText.text = getString(R.string.camera_connected)
                            binding.streamButton.isEnabled = true
                            Toast.makeText(this, "Camera connected at ${width}x${height}!", Toast.LENGTH_LONG).show()
                        }
                        break
                    }
                } catch (e: Exception) {
                    // Try next resolution
                }
            }
            
            if (!success) {
                runOnUiThread {
                    binding.statusText.text = "Unable to connect. Camera may be incompatible."
                    Toast.makeText(this, "Camera connection failed. Try USB Camera app.", Toast.LENGTH_LONG).show()
                }
            }
            
        } catch (e: Exception) {
            e.printStackTrace()
            runOnUiThread {
                val errorMsg = "Error: ${e.message ?: "Unknown"}"
                Toast.makeText(this, errorMsg, Toast.LENGTH_LONG).show()
                binding.statusText.text = errorMsg
            }
        }
    }
    
    private val listener = object : UVCCameraHelper.OnMyDevConnectListener {
        override fun onAttachDev(device: UsbDevice?) {
            runOnUiThread {
                binding.statusText.text = "USB camera attached"
                Toast.makeText(this@MainActivity, "Camera attached, requesting permission...", Toast.LENGTH_SHORT).show()
            }
            
            try {
                mCameraHelper?.requestPermission(0)
            } catch (e: SecurityException) {
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "Permission error, please reconnect camera", Toast.LENGTH_SHORT).show()
                }
            }
        }
        
        override fun onDettachDev(device: UsbDevice?) {
            mCameraHelper?.closeCamera()
            runOnUiThread {
                binding.statusText.text = getString(R.string.no_camera)
                binding.streamButton.isEnabled = false
                if (isStreaming) {
                    stopStreaming()
                }
                Toast.makeText(this@MainActivity, "USB camera disconnected", Toast.LENGTH_SHORT).show()
            }
        }
        
        override fun onConnectDev(device: UsbDevice?, isConnected: Boolean) {
            runOnUiThread {
                if (isConnected) {
                    binding.statusText.text = "Permission granted, opening camera..."
                    Toast.makeText(this@MainActivity, "Permission granted! Starting camera...", Toast.LENGTH_SHORT).show()
                    
                    // Auto-connect with delay
                    binding.cameraView.postDelayed({
                        tryConnectCamera()
                    }, 500)
                } else {
                    Toast.makeText(this@MainActivity, "Permission denied", Toast.LENGTH_SHORT).show()
                    binding.statusText.text = "USB permission denied"
                }
            }
        }
        
        override fun onDisConnectDev(device: UsbDevice?) {
            runOnUiThread {
                binding.statusText.text = getString(R.string.no_camera)
                binding.streamButton.isEnabled = false
                if (isStreaming) {
                    stopStreaming()
                }
            }
        }
    }
    
    private fun startStreaming() {
        try {
            if (mCameraHelper?.isCameraOpened != true) {
                Toast.makeText(this, "Camera not connected", Toast.LENGTH_SHORT).show()
                return
            }
            
            streamingServer = StreamingServer(streamPort)
            streamingServer?.start()
            
            isStreaming = true
            binding.streamButton.text = getString(R.string.stop_streaming)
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
        binding.streamButton.text = getString(R.string.start_streaming)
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
    
    override fun onSurfaceCreated(p0: CameraViewInterface, p1: Surface) {
    }
    
    override fun onSurfaceChanged(p0: CameraViewInterface, p1: Surface, p2: Int, p3: Int) {
    }
    
    override fun onSurfaceDestroy(p0: CameraViewInterface, p1: Surface) {
    }
    
    override fun onDestroy() {
        mCameraHelper?.release()
        streamingServer?.stop()
        super.onDestroy()
    }
}
