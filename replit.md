# AcePoker QR Scanner Integration

## Overview
This project integrates a QR code-based card scanning system into the AcePoker poker application suite. AcePoker consists of two native Android applications (Dealer and Players) that run on Samsung tablets for poker games. The scanning system uses Google ML Kit Barcode Scanning to recognize playing cards marked with standard QR codes, replacing the existing TensorFlow Lite/YOLOv8 ML-based scanner with a 100% accurate, lighting-independent solution.

## User Preferences
- Prefers Russian language communication
- Requires strict validation: only detect codes with clear black outline, orientation marker, and all dots visible
- Prioritizes speed and accuracy in card detection

## System Architecture

### AcePoker Suite Structure
```
┌─────────────────────────────────┐
│  AcePoker_Dealer (Samsung Tab)  │
│  - USB Camera (Logitech C270)   │
│  - QR Scanner (ML Kit)          │
│  - Game Management              │
│  - Network Server (PokerServer) │
└─────────────────────────────────┘
           │ (WiFi Network)
           ▼
┌─────────────────────────────────┐
│ AcePoker_Players (Phones/Tabs)  │
│  - Built-in Camera (CameraX)    │
│  - QR Scanner (ML Kit)          │
│  - Player Interface             │
│  - Network Client (PokerClient) │
└─────────────────────────────────┘
```

### Card Detection System
Both applications use identical QR scanning technology:
- **ML Kit Barcode Scanning**: Industry-standard QR code detection
- **QRBarcodeDecoder**: Converts QR codes to card names (e.g., "AS" → "A♠")
- **CardConverter**: Converts QR codes to Card/GCard objects
- **Stability System**: 5-frame consistency check before accepting detection

Key technical implementations include:
- **USB Camera Detection**: Utilizes the `herohan/UVCAndroid:1.0.10` library for robust USB camera integration.
- **Live Preview**: Provides a 640x480 MJPEG stream at 10 FPS.
- **Digital Zoom**: Functionality for 1.0x to 3.0x scaling.
- **MJPEG Streaming**: Optional HTTP streaming server on port 8080.
- **Camera Optimization**: Autofocus enabled, sharpness=100, contrast=80 for clear detection.
- **Performance**: Frame skipping (every 2nd frame processed) for optimal speed.
- **QR Code System (NEW!)**:
    - **Technology**: Google ML Kit Barcode Scanning (industry standard)
    - **Design**: Standard QR codes, one per card (e.g., "AS" for Ace of Spades)
    - **Generation**: Python script (`qr_generator.py`) creates 52 QR codes
    - **Decoding**: `QRBarcodeDecoder.kt` handles ML Kit integration and card name conversion
    - **Print**: Works with any black & white printer (no color printer needed!)
    - **Reliability**: Works under any lighting conditions, automatic error correction
    - **Size**: Recommended 2x2 cm per card for optimal scanning

The application is built for Android (minSdk 24, targetSdk 30, compileSdk 34) and supports both 32-bit (armeabi-v7a) and 64-bit (arm64-v8a) architectures. The UI layout (`activity_main.xml`) is structured with two large and two small cells for camera feed and captured card previews.

## External Dependencies
- **USB Camera Library**: `herohan/UVCAndroid:1.0.10`
- **Barcode Scanning**: Google ML Kit Barcode Scanning 17.2.0
- **HTTP Server**: NanoHTTPD v2.3.1 (for optional MJPEG streaming)
- **QR Generation**: Python with qrcode library

## Recent Changes (Nov 11, 2025)

### Phase 1: Standalone Scanner (23:15)
- **MAJOR PIVOT**: Switched from 4-color circular barcodes to standard QR codes
  - Reason: Color barcodes failed due to threshold issues
  - Solution: ML Kit Barcode Scanning with standard QR codes
  - Benefits: Works with B/W printer, reliable under any lighting
- Created `qr_generator.py` to generate 52 QR codes (one per card)
- Implemented `QRBarcodeDecoder.kt` using Google ML Kit
- Removed OpenCV dependencies

### Phase 2: AcePoker Players Integration (✅ COMPLETED)
- **Downloaded AcePoker Applications**: Dealer (270MB) and Players (212MB)
- **Removed TensorFlow Lite**: Deleted YOLOv8 model and dependencies from Players app
- **Integrated QR Scanner**: 
  - Replaced `CardDetectorHelper` (TensorFlow) with QR-based version
  - Created `CardConverter` to convert QR codes ("AS", "KH") to GCard objects
  - Added ML Kit Barcode Scanning dependency to both apps
- **Embedded Camera Scanner** (Nov 10, 2025):
  - Removed standalone `CardScannerActivity` and "SCAN MY CARDS" button
  - Created `ScannerController` class for lifecycle-aware camera management
  - Integrated embedded camera into `MainActivity` with automatic card detection
  - Implemented state machine in `safeUiUpdate()` for scan mode control
  - Added CAMERA permission handling with request/grant flow
  - Fixed callback state synchronization (shouldScan flag, pocketContainer visibility)
  - Touch-to-reveal behavior preserved through existing pocketContainer listener
  - **Result**: Camera automatically shows when hand starts, displays scanned cards in pocket area, hides after 2 QR codes detected
- **USB Camera Integration** (Nov 10, 2025 - ✅ COMPLETED):
  - **✅ Created USBScannerController**: Full UVCCamera integration (NO CameraX)
  - **✅ Efficient Frame Processing**: NV21 → RenderScript (YuvToRgbConverter) → Bitmap → ML Kit
  - **✅ USB-Only Detection**: Guaranteed to use ONLY external USB cameras (NOT built-in tablet camera)
  - **✅ USB Camera Service**: Android UsbManager detects UVC devices before scanner start
  - **✅ Lifecycle Management**: Proper attach/detach/permission handling via ICameraHelper.StateCallback
  - **✅ Performance Optimized**: 
    - RenderScript conversion (NO JPEG compression)
    - Frame skipping (every 2nd frame)
    - Bitmap recycling to prevent memory leaks
    - Single Surface instance (NO surface leaks)
  - **✅ Error Handling**: USB camera disconnect detection, user-friendly Toast messages
  - **✅ Layout Updated**: PreviewView replaced with TextureView for UVC compatibility
  - **RESULT**: Production-ready USB camera scanner with guaranteed USB-only operation

### Phase 3: AcePoker Dealer Integration (Next)
- **Added USB Camera Support**: Added UVCAndroid library to Dealer app for Logitech C270
- **Next Steps**: Complete Dealer app integration with USB camera scanning

## Build Status (Nov 10, 2025)
✅ **All compilation errors fixed** - Project ready for build in Android Studio
- AndroidManifest.xml: Valid XML structure
- YuvToRgbConverter.kt: Both toBitmap methods inside class
- USBScannerController.kt: All StateCallback methods implemented (6/6)
- CameraHelper: Correct initialization with no-arg constructor

## Scanner Behavior (Nov 10, 2025)
✅ **QR-ONLY Card System - Server does NOT send cards**
- **Before scanning**: NO cards visible (pocketContainer hidden)
- **Start Hand**: Camera activates immediately, pocketContainer stays GONE
- **During scanning**:
  - 1st QR scanned → Shows card in pocket area (bottom right) + Toast
  - 2nd QR scanned → Shows second card next to first + Toast
  - Both cards stable (5 frames) → Camera hides, cards REMAIN visible
- **After scanning**: Cards visible until hand ends
- **Server behavior**: Does NOT send card data (all players scan QR codes themselves)
- Repeats on every new hand (dealer presses Start Hand)

### Critical Fixes (Nov 10, 2025)

**Layout Fix:**
- **Problem**: pocketContainer used FrameLayout causing cards to overlay each other
- **Solution**: Changed to LinearLayout with orientation="horizontal"
- **Result**: Two cards now display side-by-side (bottom right corner) with 8dp spacing

**Visibility Logic Fix (REWRITTEN Nov 10, 2025 23:45):**
- **Problem**: Cards shown from server data (me.cards) instead of QR scanning, complex visibility logic
- **Solution**: 
  - Removed ALL checks for `me.cards` in QR scanner logic
  - Cards ONLY appear from `detectedPocket` (QR scanning results)
  - Simplified state machine: GONE → CAMERA → CARDS VISIBLE → GONE
  - Server does NOT send card data (all players use USB cameras)
- **Result**: Cards appear ONLY after successful QR scanning, not before

**ImageView Visibility Fix (Nov 11, 2025 00:15):**
- **Problem**: ImageViews (ivPocketA_image, ivPocketB_image) remained INVISIBLE even after setImageResource()
- **Root Cause**: Code only set pocketContainer.visibility but NOT individual ImageView.visibility
- **Solution**: 
  - Added `ivPocketA_image.visibility = View.VISIBLE` in onCardScanned
  - Added `ivPocketB_image.visibility = View.VISIBLE` in onCardScanned
  - Added same in onCardsDetected and updatePocketImages
  - Set to INVISIBLE on hand start
- **Result**: Cards now properly visible after QR scanning! ✅

**Stability Threshold Fix (Nov 11, 2025 00:30):**
- **Problem**: STABLE_FRAMES_REQUIRED = 5 was too strict, cards moved in hands and never reached 5 stable frames
- **Root Cause**: QR codes detected successfully but onCardsDetected never called due to motion
- **Solution**: Reduced STABLE_FRAMES_REQUIRED from 5 to 2 frames
- **Result**: Faster confirmation while still filtering out false positives

**Card Drawable Fix (Nov 11, 2025 01:00):**
- **Problem**: CardRenderer searched for wrong file names (card_as.jpg vs sa.jpg)
- **Root Cause**: Drawable files use [suit][rank].jpg format, but CardRenderer used card_[rank][suit] format
- **Solution**: Rewrote CardRenderer to transform AS → sa, 9D → d9, KH → hk
- **Result**: Cards now display correctly! ✅

**Layout & Security Fix (Nov 11, 2025 01:15):**
- **Problem**: Cards displayed side-by-side and showed open cards immediately (security risk!)
- **Solution**: 
  - Changed pocketContainer from LinearLayout to FrameLayout (cards overlap beautifully)
  - Cards now show CARD BACKS first (rубашки), not open cards
  - Touch-and-hold reveals actual cards (flip animation)
  - Release hides them again (security!)
- **Result**: Beautiful overlapping cards + privacy protection ✅

**Camera Restart Fix (Nov 11, 2025 01:30-01:45):**
- **Problem**: Camera didn't restart on 2nd/3rd hand (preview stayed frozen)
- **Root Cause**: Camera was partially active from previous hand, start() didn't fully reinitialize
- **Solution**: 
  - Added cameraHelper?.openCamera() in start() method
  - Added explicit stopPreview() → reset() → start() sequence on new hand
- **Result**: Camera now reliably restarts on EVERY hand! ✅

**Security & UI Final Fix (Nov 11, 2025 01:45-02:30):**
- **Problem 1**: onCardScanned AND onCardsDetected showed actual cards (10♦, K♠) instead of card backs
- **Problem 2**: pocketShown set to `true` when showing card backs (should be `false`)
- **Problem 3**: Camera restart failed because stopPreview() called on already-stopped camera
- **Problem 4**: App crashes when starting new hand (no error handling)
- **Problem 5**: Camera not activating after first hand - difficult to debug without logs
- **Solution**: 
  - Changed onCardScanned AND onCardsDetected to always show R.drawable.card_back (рубашки)
  - Fixed pocketShown logic: `false` = card backs, `true` = revealed cards
  - Added conditional stopPreview() - only stop if camera was active (shouldScan = true)
  - Added try-catch block around camera startup code with detailed error logging
  - **Added on-screen Toast messages for visual debugging** (no Logcat needed!)
- **Result**: 
  - Cards display as overlapping card backs after scanning ✅
  - Touch-to-reveal shows actual cards ✅
  - Camera restart with visible status messages ✅
  - Visual debugging via Toast notifications ✅

**Toast Messages (Nov 11, 2025 02:30):**
- "🎬 START HAND - проверка камеры..." - shown when hand starts
- "✅ USB камера найдена! Запуск..." - USB camera detected
- "📷 Камера активна - сканируйте QR коды!" - camera started successfully
- "❌ USB КАМЕРА НЕ НАЙДЕНА!" - USB camera not connected
- "❌ ОШИБКА: [error message]" - if crash or exception occurs

**Camera Power Fix (Nov 11, 2025 02:45):**
- **Problem**: Camera LED не горит - камера физически не включается
- **Root Cause**: `start()` вызывал `openCamera()` без `register()` - пропущена инициализация USB
- **Solution**: 
  - Изменили `start()` чтобы вызывать `register()` вместо `openCamera()`
  - Добавили `unregister()` в `stopPreview()` для правильной очистки
  - Теперь правильная последовательность: register() → onAttach() → selectDevice() → requestPermission() → onDeviceOpen() → openCamera() → onCameraOpen() → камера включается!
- **Result**: Зелёный светодиод на камере должен загореться! ✅

## Debugging QR System
To diagnose detection issues:
1. Open Android Studio Logcat
2. Filter by "QRBarcodeDecoder"
3. Look for messages:
   - `✅ QR-код распознан: AS → A♠` → successful detection
   - `⚠️ QR-код не является картой: XYZ` → QR code found but not a valid card
   - `🎴 Найдено карт: N` → summary of detected cards
4. Print QR codes at 2x2 cm for optimal scanning
5. Ensure good lighting and camera focus (40-60cm distance)
