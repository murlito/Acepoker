package com.example.acepoker.usb

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.util.Log
import com.herohan.uvcapp.CameraHelper
import com.serenegiant.usb.common.AbstractUVCCameraHandler

class USBCameraService(private val context: Context) {
    
    interface Listener {
        fun onUSBCameraAttached(device: UsbDevice)
        fun onUSBCameraDetached(device: UsbDevice)
        fun onUSBPermissionGranted(device: UsbDevice)
        fun onUSBPermissionDenied(device: UsbDevice)
    }
    
    private var cameraHelper: CameraHelper? = null
    private var listener: Listener? = null
    
    fun setListener(listener: Listener?) {
        this.listener = listener
    }
    
    fun register() {
        if (cameraHelper == null) {
            cameraHelper = CameraHelper()
            cameraHelper?.setStateCallback(stateCallback)
        }
        cameraHelper?.register(context)
        Log.d(TAG, "📷 USB Camera Service registered")
    }
    
    fun unregister() {
        cameraHelper?.unregister()
        Log.d(TAG, "📷 USB Camera Service unregistered")
    }
    
    fun hasUSBCamera(): Boolean {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
        val deviceList = usbManager?.deviceList ?: return false
        
        for (device in deviceList.values) {
            if (isUVCCamera(device)) {
                Log.d(TAG, "✅ USB Camera found: ${device.productName}")
                return true
            }
        }
        
        Log.d(TAG, "❌ No USB Camera connected")
        return false
    }
    
    fun getUSBCameraDevice(): UsbDevice? {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
        val deviceList = usbManager?.deviceList ?: return null
        
        for (device in deviceList.values) {
            if (isUVCCamera(device)) {
                return device
            }
        }
        return null
    }
    
    fun requestPermission(device: UsbDevice) {
        cameraHelper?.requestPermission(context, device)
    }
    
    private fun isUVCCamera(device: UsbDevice): Boolean {
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            // USB_CLASS_VIDEO = 14
            if (intf.interfaceClass == 14) {
                return true
            }
        }
        return false
    }
    
    private val stateCallback = object : CameraHelper.StateCallback {
        override fun onAttach(device: UsbDevice) {
            Log.d(TAG, "🔌 USB device attached: ${device.productName}")
            listener?.onUSBCameraAttached(device)
        }
        
        override fun onDeviceOpen(device: UsbDevice, isFirstOpen: Boolean) {
            Log.d(TAG, "✅ USB permission granted: ${device.productName}")
            listener?.onUSBPermissionGranted(device)
        }
        
        override fun onCameraOpen(device: UsbDevice) {
            Log.d(TAG, "📷 USB camera opened: ${device.productName}")
        }
        
        override fun onCameraClose(device: UsbDevice) {
            Log.d(TAG, "📷 USB camera closed")
        }
        
        override fun onDeviceClose(device: UsbDevice) {
            Log.d(TAG, "🔌 USB device closed")
        }
        
        override fun onDetach(device: UsbDevice) {
            Log.d(TAG, "🔌 USB device detached")
            listener?.onUSBCameraDetached(device)
        }
        
        override fun onCancel(device: UsbDevice) {
            Log.d(TAG, "❌ USB permission denied")
            listener?.onUSBPermissionDenied(device)
        }
    }
    
    fun release() {
        unregister()
        cameraHelper?.release()
        cameraHelper = null
        listener = null
        Log.d(TAG, "🛑 USB Camera Service released")
    }
    
    companion object {
        private const val TAG = "USBCameraService"
    }
}
