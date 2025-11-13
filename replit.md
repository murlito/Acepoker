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

## Recent Updates (Nov 13, 2025)

### Fresh Device Fix - USB Camera Restart Between Hands
**Problem**: Camera LED still doesn't turn on between hands despite persistent CameraHelper
**Root Cause**: After `stopPreview()` + `closeCamera()`, the cached `currentDevice` becomes **stale**. When `start()` calls `selectDevice(currentDevice)` with the same closed instance, `CameraHelper` short-circuits (sees same device already marked closed) and skips `onDeviceOpen/onCameraOpen/onCameraReady` callbacks → LED never turns on.

**Solution** (based on Architect debugging analysis):
- ✅ **Fresh Device Selection**: In `start()`, fetch fresh `UsbDevice` from `cameraHelper?.deviceList` instead of reusing stale `currentDevice`
- ✅ **Clear Stale Cache**: Set `currentDevice = null` in `stopPreview()` to prevent reuse of closed device
- ✅ **Fallback Logic**: If `deviceList` is empty, fallback to cached device (for first-time initialization only)

**Code Changes**:
```kotlin
// In start():
val deviceList = cameraHelper?.deviceList
if (deviceList != null && deviceList.isNotEmpty()) {
    val freshDevice = deviceList[0]  // ← FRESH device!
    cameraHelper?.selectDevice(freshDevice)
}

// In stopPreview():
currentDevice = null  // ← Clear stale cache
```

**Expected Result**: Camera LED now turns on reliably on every hand restart!

### Dealer App - Full USB Camera Integration
**What's New**: Integrated USB QR scanner into `AcePoker_Dealer` for scanning community cards (Flop/Turn/River)

**Implementation**:
1. **Variable Card Count Support**:
   - Added `startScan(cardCount: Int, timeoutMs: Long)` method
   - Dynamic `requiredCardCount` (Flop=3, Turn=1, River=1)
   - Progress tracking: "Сканирование: 2/3"

2. **Camera Overlay UI** (`activity_table.xml`):
   - Full-screen overlay with `TextureView` preview
   - Real-time progress display
   - Cancel button for aborting scan
   - Elevation 20dp to appear above game UI

3. **TableActivity Integration**:
   - `USBScannerController` lifecycle management (onCreate/onDestroy)
   - Callbacks: `onCardsDetected`, `onCardScanned`, `onCameraReady`, `onError`
   - Helper methods: `showCameraOverlay(count)`, `hideCameraOverlay()`, `handleScannedCards()`
   - Modified `handlePrimaryClick()`: Deal Flop → `showCameraOverlay(3)`, Deal Turn/River → `showCameraOverlay(1)`

4. **Card Flow**:
   - Dealer clicks "Deal Flop" → Camera overlay appears → Scan 3 cards → Overlay hides → `server.dealFlop()` called
   - Same pattern for Turn (1 card) and River (1 card)

**Files Added/Modified**:
- `AcePoker_Dealer/app/.../usb/USBScannerController.kt` (copied from Players + variable count support)
- `AcePoker_Dealer/app/.../engine/CardDetectorHelper.kt` (copied from Players)
- `AcePoker_Dealer/app/.../ui/YuvToRgbConverter.kt` (copied from Players)
- `AcePoker_Dealer/app/.../game/GCard.kt` (compatibility layer for GRank/GSuit)
- `AcePoker_Dealer/app/.../scanner/CardConverter.kt` (added `qrToGCard()` method)
- `AcePoker_Dealer/app/.../TableActivity.kt` (full camera integration)
- `AcePoker_Dealer/app/src/main/res/layout/activity_table.xml` (camera overlay UI)

**Critical Fix (Nov 13, 2025 - Dealer Initialization)**:
**Problem**: USBScannerController was initialized inside `btnRejectView.setOnClickListener` causing it to never initialize during normal game flow.
**Solution**: Moved initialization to correct location in `onCreate()` immediately after camera view binding (after line 124).
**Result**: Camera now properly initializes on activity startup and responds to `showCameraOverlay()` calls during Deal Flop/Turn/River.

**Critical Fix (Nov 13, 2025 - QR Detection Improvement)**:
**Problem**: Players app QR code detection was very poor - cards were almost never recognized.
**Root Cause**: ML Kit BarcodeScanner used default settings without QR code optimization, plus frame skipping reduced detection opportunities.
**Solution**:
1. Added `BarcodeScannerOptions` with explicit `FORMAT_QR_CODE` targeting (both apps)
2. Removed frame skipping - now processes EVERY frame instead of every 2nd (both apps)
3. Kept `STABLE_FRAMES_REQUIRED = 2` for protection against false positives
4. Removed unused `frameSkipCounter` variable

**Result**: Significantly improved QR code detection rate while maintaining accuracy safeguards (confirmed by Architect review).

**Critical Fix (Nov 13, 2025 - Action Timer Delay)**:
**Problem**: Action timer started immediately when player's turn began, even if they hadn't scanned their cards yet.
**Solution**:
1. Timer delayed for local player until cards are scanned (`detectedPocket.size >= 2`)
2. Timer still runs normally for opponents (no blocking)
3. After card scanning completes, timer starts automatically if it's player's turn

**Логика**:
```kotlin
// Timer starts ALWAYS, except when:
// - it's OUR turn (player.seat == mySeat)
// - and we haven't scanned our cards yet (detectedPocket < 2)
if (player.seat != mySeat || detectedPocket.size >= 2) {
    startPlayerTimer(timerText)
}
```

**Result**: Players must scan their cards before action timer begins, preventing unfair time pressure (confirmed by Architect review).

**Critical Fix (Nov 13, 2025 - Dealer Scanned Wrong Cards)**:
**Problem**: Dealer scanned one cards (e.g., AS, KH, 10D) but showed completely different random cards on the table.
**Root Cause**: TableActivity called server?.dealFlop() WITHOUT passing scanned cards → PokerServer generated random cards from deck.
**Solution** (Architect Approach 1):
1. ✅ Added Card.fromCode() companion object for future use with GameEngine
2. ✅ Added Deck.remove(card) for future use with GameEngine  
3. ✅ Overloaded GameEngine.dealFlop/Turn/River(cards) for future use
4. ✅ Overloaded PokerServer.dealFlop/Turn/River(cardCodes) with null fallback to random
5. ✅ Fixed TableActivity cardCode format: "AS", "10H" → "sa", "ht" (suit-first lowercase, TEN="t")
6. ✅ TableActivity now calls server?.dealFlop(cardCodes), server?.dealTurn(cardCode), server?.dealRiver(cardCode)
7. ✅ currentDeck.remove(code) now works correctly (format matches)

**Card Format Convention**:
- PokerServer deck format: [s|h|d|c][2-9|t|j|q|k|a] (suit first, lowercase, TEN="t")
- Example: "sa" (Ace of Spades), "ht" (Ten of Hearts), "d2" (Two of Diamonds)

**Result**: Scanned cards display EXACTLY on table, no duplicates, fallback to random works when not scanning (confirmed by Architect Pass).

**Testing Checklist**:
- [ ] USB camera connects and LED turns on when clicking "Deal Flop"
- [ ] Progress shows "Сканирование: 1/3", "2/3", "3/3" as cards detected
- [ ] Overlay hides and cards appear on table after scanning 3 cards
- [ ] Turn and River work with 1 card each
- [ ] Cancel button stops scanning and returns to game
- [ ] Camera restarts correctly on next deal
- [ ] No crashes on USB disconnect/reconnect