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
        Log.d(TAG, "🔍 Проверка USB устройств...")
        
        val deviceList = usbManager?.deviceList
        if (deviceList == null) {
            Log.e(TAG, "❌ UsbManager.deviceList = null!")
            return false
        }
        
        Log.d(TAG, "📱 Найдено USB устройств: ${deviceList.size}")
        
        for ((index, device) in deviceList.values.withIndex()) {
            Log.d(TAG, "  Устройство #$index:")
            Log.d(TAG, "    Название: ${device.productName ?: "Unknown"}")
            Log.d(TAG, "    VID: ${device.vendorId}, PID: ${device.productId}")
            Log.d(TAG, "    Интерфейсов: ${device.interfaceCount}")
            
            for (i in 0 until device.interfaceCount) {
                val intf = device.getInterface(i)
                Log.d(TAG, "      Интерфейс #$i: класс=${intf.interfaceClass}, подкласс=${intf.interfaceSubclass}")
            }
            
            if (isUVCCamera(device)) {
                Log.d(TAG, "✅ USB КАМЕРА НАЙДЕНА: ${device.productName}")
                return true
            }
        }
        
        Log.w(TAG, "❌ USB камера не найдена среди ${deviceList.size} устройств")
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
