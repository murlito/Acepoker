package com.example.acepoker.usb

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.util.Log

/**
 * Simple USB Camera detection service
 * Uses Android UsbManager to check for connected USB cameras (UVC devices)
 */
class USBCameraService(private val context: Context) {
    
    private val usbManager: UsbManager? by lazy {
        context.getSystemService(Context.USB_SERVICE) as? UsbManager
    }
    
    /**
     * Check if any USB camera (UVC device) is connected
     */
    fun hasUSBCamera(): Boolean {
        val deviceList = usbManager?.deviceList ?: return false
        
        for (device in deviceList.values) {
            if (isUVCCamera(device)) {
                Log.d(TAG, "✅ USB Camera found: ${device.productName ?: "Unknown"} (VID: ${device.vendorId}, PID: ${device.productId})")
                return true
            }
        }
        
        Log.d(TAG, "❌ No USB Camera connected")
        return false
    }
    
    /**
     * Get the first connected USB camera device
     */
    fun getUSBCameraDevice(): UsbDevice? {
        val deviceList = usbManager?.deviceList ?: return null
        
        for (device in deviceList.values) {
            if (isUVCCamera(device)) {
                return device
            }
        }
        return null
    }
    
    /**
     * Check if device is a UVC (USB Video Class) camera
     * UVC devices have interface class 14 (USB_CLASS_VIDEO)
     */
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
    
    /**
     * Get list of all connected USB cameras
     */
    fun getUSBCameraList(): List<UsbDevice> {
        val deviceList = usbManager?.deviceList ?: return emptyList()
        return deviceList.values.filter { isUVCCamera(it) }
    }
    
    companion object {
        private const val TAG = "USBCameraService"
    }
}
