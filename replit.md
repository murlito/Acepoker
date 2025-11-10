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

### USB Camera Initialization - API Method Correction
**Problem**: Camera LED doesn't turn on between hands (only works on physical reconnect)
**Root Causes**:
1. Used wrong API methods: `register()` / `unregister()` / `getDeviceList()` don't exist
2. USB monitor was never registered before checking device list
3. `stopPreview()` didn't properly unregister USB monitor

**Solution**:
- ✅ Corrected API calls:
  - `cameraHelper.registerUsbMonitor(context)` instead of `register()`
  - `cameraHelper.unregisterUsbMonitor()` instead of `unregister()`
  - `cameraHelper.deviceList` (property) instead of `getDeviceList()`
- ✅ Added `onCameraReady()` callback for accurate camera status
- ✅ Implemented proper re-initialization flow: `registerUsbMonitor()` → check `deviceList` → `selectDevice()` → `onDeviceOpen()` → `openCamera()` → `onCameraOpen()` → LED on!
- ✅ Added DEBUG Toast messages for troubleshooting without Logcat
- ✅ 300ms delay after `registerUsbMonitor()` to allow USB enumeration

**Expected Result**: Camera LED should turn on automatically on each new hand without physical reconnection.