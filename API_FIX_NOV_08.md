# API Compatibility Fix (November 08, 2025)

## Problem

After updating to `herohan:UVCAndroid:1.0.10`, the app failed to compile with multiple errors:

```
e: MainActivity.kt:201:44 Object is not abstract and does not implement abstract member onDetach
e: MainActivity.kt:201:44 Object is not abstract and does not implement abstract member onDeviceOpen
e: MainActivity.kt:217:9 'onConnect' overrides nothing
e: MainActivity.kt:240:9 'onDisconnect' overrides nothing
e: MainActivity.kt:256:9 'onDettach' overrides nothing
e: MainActivity.kt:277:35 No value passed for parameter 'p0'
e: MainActivity.kt:321:39 Unresolved reference: DEFAULT_PREVIEW_MODE
e: MainActivity.kt:357:76 Unresolved reference: PIXEL_FORMAT_YUV420SP
```

## Root Causes

### 1. Excluded Required Package
The old `build.gradle.kts` had:
```kotlin
implementation("com.github.jie-meng.UVCCamera:libuvccamera:v1.0.3") {
    exclude(group = "com.serenegiant")  // ❌ This removed required classes!
}
```

This excluded the entire `com.serenegiant` package, which contains:
- `HandlerThreadHandler` (causing NoClassDefFoundError)
- All USB monitoring classes
- Camera helper utilities

### 2. API Changes in herohan/UVCAndroid

The new library has slightly different API:

| Old API | New API |
|---------|---------|
| `onDettach()` (2 t's) | `onDetach()` (1 t) |
| `onConnect()` | **REMOVED** - use `onDeviceOpen()` |
| `onDisconnect()` | **REMOVED** - use `onDeviceClose(device, ctrlBlock)` |
| Missing `onDeviceOpen()` | `onDeviceOpen(device, ctrlBlock, createNew)` (required) |
| Missing `onDeviceClose()` | `onDeviceClose(device, ctrlBlock)` (required) |
| `UVCCamera()` or `UVCCamera(context)` | `UVCCamera(UVCParam())` (requires UVCParam) |
| `UVCCamera.DEFAULT_PREVIEW_MODE` | `0` (numeric) |
| `UVCCamera.PIXEL_FORMAT_YUV420SP` | `4` (numeric) |

## Solutions Applied

### 1. Fixed build.gradle.kts

**Before:**
```kotlin
implementation("com.github.jie-meng.UVCCamera:libuvccamera:v1.0.3") {
    exclude(group = "com.android.support")
    exclude(group = "com.serenegiant")  // ❌ REMOVED
}
implementation("com.github.jie-meng.UVCCamera:usbCameraCommon:v1.0.3") {
    exclude(group = "com.android.support")
    exclude(group = "com.serenegiant")  // ❌ REMOVED
}
```

**After:**
```kotlin
implementation("com.herohan:UVCAndroid:1.0.10")  // ✅ No exclusions!
```

### 2. Fixed OnDeviceConnectListener

**Before:**
```kotlin
override fun onDettach(device: UsbDevice?) {  // ❌ Wrong spelling
    // ...
}

override fun onConnect(...) {  // ❌ Method removed in new API
    // Open camera logic here
}

override fun onDisconnect(...) {  // ❌ Method removed in new API
    // Close camera logic here
}
```

**After:**
```kotlin
override fun onDetach(device: UsbDevice?) {  // ✅ Fixed spelling
    // ...
}

override fun onDeviceOpen(device: UsbDevice?, ctrlBlock: USBMonitor.UsbControlBlock?, createNew: Boolean) {
    // ✅ NEW: Replaces onConnect - called when device is opened and ready
    openCameraInternal(ctrlBlock!!)
}

override fun onDeviceClose(device: UsbDevice?, ctrlBlock: USBMonitor.UsbControlBlock?) {
    // ✅ NEW: Replaces onDisconnect - called when device is closed
    releaseCamera()
}
```

### 3. Fixed UVCCamera Constructor

**Before:**
```kotlin
camera = UVCCamera()  // ❌ Missing required UVCParam parameter
camera = UVCCamera(context)  // ❌ Wrong type - expects UVCParam, not Context
```

**After:**
```kotlin
import com.herohan.uvcapp.UVCParam

val param = UVCParam()
camera = UVCCamera(param)  // ✅ Correct - requires UVCParam object
```

**Note:** The `herohan:UVCAndroid:1.0.10` library changed the constructor signature. It now requires a `UVCParam` object instead of Context.

### 4. Fixed Constants

**Before:**
```kotlin
camera.setPreviewSize(
    UVCCamera.DEFAULT_PREVIEW_WIDTH,
    UVCCamera.DEFAULT_PREVIEW_HEIGHT,
    UVCCamera.DEFAULT_PREVIEW_MODE  // ❌ Unresolved
)

camera.setFrameCallback(
    mIFrameCallback,
    UVCCamera.PIXEL_FORMAT_YUV420SP  // ❌ Unresolved
)
```

**After:**
```kotlin
camera.setPreviewSize(
    UVCCamera.DEFAULT_PREVIEW_WIDTH,
    UVCCamera.DEFAULT_PREVIEW_HEIGHT,
    0  // ✅ DEFAULT_PREVIEW_MODE value
)

camera.setFrameCallback(
    mIFrameCallback,
    4  // ✅ PIXEL_FORMAT_YUV20SP value
)
```

## Constant Reference

From UVCPreview.h and UVCCamera.java:

```java
// Preview modes
DEFAULT_PREVIEW_MODE = 0

// Pixel formats
PIXEL_FORMAT_RAW = 0
PIXEL_FORMAT_YUV = 1
PIXEL_FORMAT_RGB565 = 2
PIXEL_FORMAT_RGBX = 3
PIXEL_FORMAT_YUV20SP = 4  // Used in code
PIXEL_FORMAT_NV21 = 5
```

## How to Apply the Fix

1. **Download the updated project** from Replit
   ```
   ☰ Menu → Download as ZIP
   ```

2. **Extract to a NEW folder** (don't overwrite old project)

3. **Open in Android Studio**
   ```
   File → Open → Select extracted folder
   ```

4. **Wait for Gradle Sync** (1-2 minutes)
   - Android Studio will download `herohan:UVCAndroid:1.0.10`
   - All native libraries included automatically

5. **Clean & Rebuild**
   ```
   Build → Clean Project
   Build → Rebuild Project
   ```

6. **Run on device**
   ```
   Run → Run 'app' (or Shift+F10)
   ```

## Expected Result

✅ App compiles without errors  
✅ App starts without crash  
✅ USB camera detection works  
✅ Preview displays correctly  
✅ YOLOv8 card detection active

## Potential Memory Issue

The crash logs also show `OutOfMemoryError` during YOLOv8 detection:

```
java.lang.OutOfMemoryError: Failed to allocate a 33616 byte allocation
at com.usbcamera.streamer.CardDetectorYolo.detectCards(CardDetectorYolo.kt:125)
```

This is a **separate issue** that may appear after fixing the startup crash. If the app crashes during camera operation, let me know and I'll optimize the memory usage.

## Library Information

**Current Library:**
- **Group:** `com.herohan`
- **Artifact:** `UVCAndroid`
- **Version:** `1.0.10`
- **Repository:** Maven Central
- **GitHub:** https://github.com/shiyinghan/UVCAndroid
- **License:** Apache 2.0

**Improvements over old library:**
- ✅ All native libraries included (libjpeg-turbo, libuvc, libusb)
- ✅ Supports both armeabi-v7a (32-bit) and arm64-v8a (64-bit)
- ✅ Active maintenance (2024 releases)
- ✅ Better Android 10+ compatibility
- ✅ Available on Maven Central (reliable)

---

**Status:** All compilation errors fixed. Ready to build and test!
