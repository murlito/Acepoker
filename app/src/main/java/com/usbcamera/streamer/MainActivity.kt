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
        
        // Handle USB device attachment if app was launched by USB intent
        handleUsbIntent(intent)
    }
    
    override fun onNewIntent(intent: android.content.Intent?) {
        super.onNewIntent(intent)
        handleUsbIntent(intent)
    }
    
    private fun handleUsbIntent(intent: android.content.Intent?) {
        if (intent?.action == android.hardware.usb.UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            Toast.makeText(this, "USB Camera detected!", Toast.LENGTH_SHORT).show()
            try {
                mCameraHelper?.requestPermission(0)
            } catch (e: SecurityException) {
                // Permission will be requested through checkForConnectedCameras instead
            }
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
            mCameraHelper = UVCCameraHelper.getInstance()
            mCameraHelper?.initUSBMonitor(this, binding.cameraView, listener)
            mCameraHelper?.setOnPreviewFrameListener { data ->
                streamingServer?.updateFrame(data)
            }
            
            // Check for already-connected cameras after a short delay
            binding.cameraView.postDelayed({
                checkForConnectedCameras()
            }, 500)
        } catch (e: SecurityException) {
            runOnUiThread {
                binding.statusText.text = "USB Permission Error. Please reconnect camera."
                Toast.makeText(this, "USB access denied. Reconnect camera and grant permission.", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            runOnUiThread {
                binding.statusText.text = "Camera initialization failed"
                Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
    
    private fun checkForConnectedCameras() {
        try {
            val deviceList = mCameraHelper?.getUsbDeviceList()
            if (deviceList != null && deviceList.isNotEmpty()) {
                Toast.makeText(this, "Found ${deviceList.size} USB device(s)", Toast.LENGTH_SHORT).show()
                
                // Request permission for the first camera
                try {
                    mCameraHelper?.requestPermission(0)
                } catch (e: SecurityException) {
                    // Permission already handled, will try to connect anyway
                }
                
                // Try to connect after a delay (in case permission was already granted)
                binding.cameraView.postDelayed({
                    tryConnectCamera()
                }, 1500)
            } else {
                binding.statusText.text = "No USB camera detected"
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
                binding.statusText.text = "Starting camera..."
                Toast.makeText(this, "Opening camera with default settings...", Toast.LENGTH_SHORT).show()
            }
            
            // Try to open the camera with the device index
            mCameraHelper?.updateResolution(640, 480)  // Start with lower resolution
            Thread.sleep(200)
            mCameraHelper?.startPreview(binding.cameraView)
            
            // Check if camera opened successfully after delay
            binding.cameraView.postDelayed({
                if (mCameraHelper?.isCameraOpened == true) {
                    runOnUiThread {
                        binding.statusText.text = getString(R.string.camera_connected)
                        binding.streamButton.isEnabled = true
                        Toast.makeText(this, "Camera connected successfully!", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    // Try again with different resolution
                    runOnUiThread {
                        binding.statusText.text = "Retrying with 1280x720..."
                        Toast.makeText(this, "Trying different resolution...", Toast.LENGTH_SHORT).show()
                    }
                    
                    mCameraHelper?.updateResolution(1280, 720)
                    Thread.sleep(200)
                    mCameraHelper?.startPreview(binding.cameraView)
                    
                    binding.cameraView.postDelayed({
                        if (mCameraHelper?.isCameraOpened == true) {
                            runOnUiThread {
                                binding.statusText.text = getString(R.string.camera_connected)
                                binding.streamButton.isEnabled = true
                                Toast.makeText(this, "Camera connected at 720p!", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            runOnUiThread {
                                binding.statusText.text = "Camera model not compatible with this app. Try 'USB Camera' app instead."
                                Toast.makeText(this, "Incompatible camera. Use 'USB Camera' app from Play Store.", Toast.LENGTH_LONG).show()
                            }
                        }
                    }, 2000)
                }
            }, 2000)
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
                Toast.makeText(this@MainActivity, "Camera attached, requesting permission...", Toast.LENGTH_SHORT).show()
            }
            try {
                mCameraHelper?.requestPermission(0)
            } catch (e: SecurityException) {
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "USB permission error, please reconnect camera", Toast.LENGTH_SHORT).show()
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
            }
        }
        
        override fun onConnectDev(device: UsbDevice?, isConnected: Boolean) {
            runOnUiThread {
                if (isConnected) {
                    Toast.makeText(this@MainActivity, "Permission granted! Connecting camera...", Toast.LENGTH_SHORT).show()
                    mCameraHelper?.startPreview(binding.cameraView)
                    binding.statusText.text = getString(R.string.camera_connected)
                    binding.streamButton.isEnabled = true
                } else {
                    Toast.makeText(this@MainActivity, "Camera connection failed", Toast.LENGTH_SHORT).show()
                    binding.statusText.text = "Camera connection failed"
                }
            }
        }
        
        override fun onDisConnectDev(device: UsbDevice?) {
            runOnUiThread {
                Toast.makeText(this@MainActivity, "USB Camera disconnected", Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    private fun startStreaming() {
        try {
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
