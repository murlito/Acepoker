package com.usbcamera.streamer

import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.usb.UsbDevice
import android.net.wifi.WifiManager
import android.os.Bundle
import android.text.format.Formatter
import android.view.Surface
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.serenegiant.usb.CameraDialog
import com.serenegiant.usb.USBMonitor
import com.serenegiant.usb.UVCCamera
import com.usbcamera.streamer.databinding.ActivityMainBinding
import java.nio.ByteBuffer

class MainActivity : AppCompatActivity(), CameraDialog.CameraDialogParent {
    
    private lateinit var binding: ActivityMainBinding
    private var usbMonitor: USBMonitor? = null
    private var uvcCamera: UVCCamera? = null
    private var streamingServer: StreamingServer? = null
    private var isStreaming = false
    private val streamPort = 8080
    
    private val frameCallback = object : UVCCamera.OnFrameCallback {
        override fun onFrame(frame: ByteBuffer?) {
            frame?.let {
                streamingServer?.updateFrame(it)
            }
        }
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        
        setupUI()
        initializeUSBMonitor()
    }
    
    private fun setupUI() {
        binding.streamButton.setOnClickListener {
            if (isStreaming) {
                stopStreaming()
            } else {
                startStreaming()
            }
        }
        
        val ipAddress = getLocalIpAddress()
        if (ipAddress.isNotEmpty()) {
            binding.ipAddressText.text = "http://$ipAddress:$streamPort"
        }
    }
    
    private fun initializeUSBMonitor() {
        usbMonitor = USBMonitor(this, onDeviceConnectListener)
        usbMonitor?.register()
    }
    
    private val onDeviceConnectListener = object : USBMonitor.OnDeviceConnectListener {
        override fun onAttach(device: UsbDevice?) {
            device?.let {
                Toast.makeText(this@MainActivity, "USB Camera detected", Toast.LENGTH_SHORT).show()
                usbMonitor?.requestPermission(it)
            }
        }
        
        override fun onConnect(device: UsbDevice?, ctrlBlock: USBMonitor.UsbControlBlock?, createNew: Boolean) {
            ctrlBlock?.let { block ->
                try {
                    uvcCamera = UVCCamera()
                    uvcCamera?.open(block)
                    
                    val surfaceTexture = binding.cameraView.surfaceTexture
                    if (surfaceTexture != null) {
                        uvcCamera?.setPreviewSize(
                            UVCCamera.DEFAULT_PREVIEW_WIDTH,
                            UVCCamera.DEFAULT_PREVIEW_HEIGHT,
                            UVCCamera.FRAME_FORMAT_MJPEG
                        )
                        
                        val surface = Surface(surfaceTexture)
                        uvcCamera?.setPreviewDisplay(surface)
                        uvcCamera?.startPreview()
                        uvcCamera?.setFrameCallback(frameCallback, UVCCamera.PIXEL_FORMAT_YUV420SP)
                        
                        runOnUiThread {
                            binding.statusText.text = getString(R.string.camera_connected)
                            binding.streamButton.isEnabled = true
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    Toast.makeText(this@MainActivity, "Error opening camera: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
        
        override fun onDisconnect(device: UsbDevice?, ctrlBlock: USBMonitor.UsbControlBlock?) {
            uvcCamera?.close()
            uvcCamera = null
            
            runOnUiThread {
                binding.statusText.text = getString(R.string.no_camera)
                binding.streamButton.isEnabled = false
                if (isStreaming) {
                    stopStreaming()
                }
            }
        }
        
        override fun onDettach(device: UsbDevice?) {
            Toast.makeText(this@MainActivity, "USB Camera disconnected", Toast.LENGTH_SHORT).show()
        }
        
        override fun onCancel(device: UsbDevice?) {
            Toast.makeText(this@MainActivity, "Permission denied", Toast.LENGTH_SHORT).show()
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
    
    override fun onDestroy() {
        uvcCamera?.close()
        uvcCamera = null
        
        usbMonitor?.unregister()
        usbMonitor?.destroy()
        usbMonitor = null
        
        streamingServer?.stop()
        
        super.onDestroy()
    }
    
    override fun getUSBMonitor(): USBMonitor? = usbMonitor
}
