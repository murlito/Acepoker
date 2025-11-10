# AcePoker QR Scanner Integration

## Overview
This project integrates a QR code-based card scanning system into the AcePoker poker application suite, which consists of two native Android applications (Dealer and Players) running on Samsung tablets. The primary goal is to replace the existing ML-based scanner with a highly accurate, lighting-independent QR code solution using Google ML Kit Barcode Scanning. This new system ensures 100% accurate card recognition, enhancing the reliability and user experience of the AcePoker platform.

## User Preferences
- Prefers Russian language communication
- Requires strict validation: only detect codes with clear black outline, orientation marker, and all dots visible
- Prioritizes speed and accuracy in card detection

## System Architecture

### AcePoker Suite Structure
The AcePoker suite comprises two main applications: `AcePoker_Dealer` (running on Samsung Tablets with a USB Camera) and `AcePoker_Players` (running on phones/tablets with built-in cameras). Both communicate over a WiFi network.

### Card Detection System
Both Dealer and Player applications utilize identical QR scanning technology:
- **Core Technology**: Google ML Kit Barcode Scanning for robust QR code detection.
- **Card Conversion**: `QRBarcodeDecoder` converts detected QR codes (e.g., "AS") into standard card names, and `CardConverter` translates these into `Card/GCard` objects.
- **Stability System**: A 2-frame consistency check ensures detection stability before acceptance.
- **USB Camera Integration**: The `AcePoker_Dealer` app integrates USB cameras (e.g., Logitech C270) using the `herohan/UVCAndroid` library, providing live preview, digital zoom, and MJPEG streaming capabilities. It is optimized for USB-only operation with efficient frame processing (NV21 → RenderScript → Bitmap → ML Kit).
- **Embedded Camera Integration**: The `AcePoker_Players` app integrates QR scanning directly into `MainActivity` using `ScannerController` for lifecycle-aware camera management and automatic card detection.
- **QR Code Design**: Standard QR codes, one per card, generated via a Python script (`qr_generator.py`), allowing for black & white printing and reliable scanning under various lighting conditions.
- **Android Platform**: Built for Android (minSdk 24, targetSdk 30, compileSdk 34) supporting armeabi-v7a and arm64-v8a architectures.
- **UI/UX**: The UI displays scanned cards in a `FrameLayout` with card backs shown initially. A touch-and-hold gesture reveals the actual card, providing privacy and a clean interface. Cards appear only after successful QR scanning and remain visible until the hand ends. The camera activates automatically at the start of each hand and hides after two cards are detected.

## External Dependencies
- **USB Camera Library**: `herohan/UVCAndroid:1.0.10`
- **Barcode Scanning**: Google ML Kit Barcode Scanning 17.2.0
- **HTTP Server**: NanoHTTPD v2.3.1 (for optional MJPEG streaming)
- **QR Generation**: Python with `qrcode` library

## Recent Fixes (Nov 11, 2025)

### USB Camera Restart - Persistent CameraHelper Pattern
**Problem**: Camera LED doesn't turn on between hands (only works on physical reconnect)
**Root Causes**:
1. Recreated `CameraHelper()` on every `start()` - destroyed USB monitor session
2. `onAttach()` callback only fires when Android broadcasts USB_DEVICE_ATTACHED (physical connection)
3. Already-connected cameras don't trigger `onAttach()` on second initialization
4. Tried non-existent API methods: `register()`, `registerUsbMonitor()`, `hasPermission()`, `requestPermission()`

**Solution** (based on Architect analysis + official UVCAndroid demo pattern):
- ✅ **Persistent CameraHelper**: Create ONCE, keep alive across hands, only `release()` in `shutdown()`
- ✅ **Cache currentDevice**: Save `UsbDevice` from `onAttach()` and `onDeviceOpen()` callbacks
- ✅ **Explicit restart**: In `start()`, if `currentDevice != null` → call `selectDevice(currentDevice)` directly
- ✅ **Proper stop**: `stopPreview()` calls `stopPreview()` + `closeCamera()` but NOT `release()`
- ✅ **Callback chain**: `selectDevice()` → `onDeviceOpen()` → `openCamera()` → `onCameraOpen()` → `startPreview()` → LED on!
- ✅ Added `onCameraReady()` callback to show Toast ONLY when camera physically ready
- ✅ Added DEBUG Toast messages for visual troubleshooting without Logcat

**Expected Result**: Camera LED turns on automatically on each new hand without physical reconnection!